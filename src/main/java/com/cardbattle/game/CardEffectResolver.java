package com.cardbattle.game;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.cardbattle.dto.CardVO;
import com.cardbattle.dto.GamePlayerVO;

/**
 * 카드 제출과 방어 선택을 메모리의 GameState에 적용한다 (5.3~5.8, 순수 로직, DB·서블릿 의존 없음).
 * 처리 순서: 검증 → 카드를 버린 더미로 → 강화·교환 마법 → 메인 카드 효과(공격이면 방어 선택 단계 포함)
 * → 탈락·순위 → 신의 스킬 → 탈락·순위 → 승자 확인 → 낸 사람 드로우 → 다음 턴(피로, 빈 손패 보충).
 * 8단계에서 GameService가 DB에서 GameState를 만들고 이 결과를 저장한다.
 */
public class CardEffectResolver {

    private final Random random;
    private final TurnManager turnManager = new TurnManager();
    private final DeckBuilder deckBuilder = new DeckBuilder();
    private final RankResolver rankResolver = new RankResolver();
    private final GodSkillResolver godSkillResolver = new GodSkillResolver();

    public CardEffectResolver(Random random) {
        this.random = random;
    }

    // =====================================================================
    // 카드 제출
    // =====================================================================

    /** 검증된 제출 내용 */
    private record Play(int actor, CardInstance main, CardInstance magic, CardInstance swap,
                        Integer target, boolean useGod, Integer godTarget) {
    }

    /** 카드를 낸다. 공격 대상 중 막기 카드를 가진 사람이 있으면 phase=RESPONSE로 멈춘다. */
    public void play(GameState g, PlayRequest r) throws RuleException {
        Play p = validatePlay(g, r);
        GamePlayerVO actor = g.player(p.actor());

        // 메인 카드와 마법 카드를 버린 더미로
        moveToDiscard(g, p.actor(), p.main());
        if (p.magic() != null) {
            moveToDiscard(g, p.actor(), p.magic());
        }
        g.getLogs().add(actor.getNickname() + ": " + p.main().card().getName()
                + (p.magic() != null ? " + " + p.magic().card().getName() : "")
                + (p.target() != null && CardRules.isAttack(p.main().card()) && "SINGLE".equals(p.main().card().getTargetType())
                        ? " → " + g.player(p.target()).getNickname() : ""));

        // 1) 강화·교환 마법
        int defenseBonus = 0;
        if (p.magic() != null) {
            CardVO magic = p.magic().card();
            switch (magic.getEffect()) {
                case "DEF_UP" -> defenseBonus = GameConfig.scale(magic.getPower(), g.getStartHp());
                case "CARD_SWAP" -> swapCards(g, p.actor(), p.swap());
                case "HP_SWAP" -> swapHp(g, p.actor());
                default -> { }
            }
        }

        // 2) 메인 카드 효과
        CardVO main = p.main().card();
        if (CardRules.isAttack(main)) {
            PendingAttack attack = new PendingAttack();
            attack.setAttackerSeat(p.actor());
            attack.setCard(p.main());
            attack.setTargetSeat("SINGLE".equals(main.getTargetType()) ? p.target() : null);
            attack.setMagic(p.magic());
            attack.setUseGod(p.useGod());
            attack.setGodTargetSeat(p.godTarget());

            List<Integer> responders = new ArrayList<>();
            if (!hasMagic(attack, "PIERCE")) {
                for (int seat : attackTargets(g, attack)) {
                    // 빛의 수호가 켜진 사람은 수호가 먼저 소모되므로 선택이 생기지 않는다
                    if (!g.player(seat).isGuard() && hasBlockCard(g, seat)) {
                        responders.add(seat);
                    }
                }
            }
            if (!responders.isEmpty()) {
                g.setPhase("RESPONSE");
                g.setPending(attack);
                g.getResponses().clear();
                for (int seat : responders) {
                    g.getResponses().put(seat, new Response());
                }
                g.getLogs().add("방어 선택을 기다립니다.");
                return;
            }
            Map<Integer, Integer> hpBefore = snapshotHp(g);
            resolveAttack(g, attack);
            finishAction(g, p.actor(), p.useGod(), p.godTarget(), hpBefore);
        } else {
            Map<Integer, Integer> hpBefore = snapshotHp(g);
            if (CardRules.isArmor(main)) {
                CardRules.addShield(actor, GameConfig.scale(main.getPower(), g.getStartHp()) + defenseBonus);
            } else if (CardRules.isHeal(main)) {
                CardRules.heal(actor, GameConfig.scale(main.getPower(), g.getStartHp()), g.getStartHp());
            }
            finishAction(g, p.actor(), p.useGod(), p.godTarget(), hpBefore);
        }
    }

    /** 카드 제출 검증 (5.3, 5.4, 2절 카드 제출 처리 순서 1번) */
    private Play validatePlay(GameState g, PlayRequest r) throws RuleException {
        requireTurn(g, r.getSeat());
        int actor = r.getSeat();
        GamePlayerVO me = g.player(actor);

        CardInstance main = findInHand(g, actor, r.getMainCardId());
        if (main == null) {
            throw new RuleException("손패에 없는 카드입니다.");
        }
        CardVO mc = main.card();
        if (CardRules.isBlock(mc)) {
            throw new RuleException("막기 카드는 공격받을 때만 쓸 수 있습니다.");
        }
        if (CardRules.isMagic(mc)) {
            throw new RuleException("마법 카드는 공격·방어·치유 카드와 함께만 낼 수 있습니다.");
        }

        Integer target = r.getTargetSeat();
        if (CardRules.isAttack(mc) && "SINGLE".equals(mc.getTargetType())) {
            if (target == null || !CardRules.isAliveOther(g, actor, target)) {
                throw new RuleException("공격 대상을 올바르게 골라 주세요. (자신 제외, 생존자만)");
            }
        } else {
            target = null;
        }

        CardInstance magic = null;
        CardInstance swap = null;
        boolean recast = false;
        if (r.getMagicCardId() != null) {
            if (r.getMagicCardId() == main.gameCardId()) {
                throw new RuleException("같은 카드를 두 번 낼 수 없습니다.");
            }
            magic = findInHand(g, actor, r.getMagicCardId());
            if (magic == null) {
                throw new RuleException("손패에 없는 마법 카드입니다.");
            }
            CardVO m = magic.card();
            if (!CardRules.isMagic(m)) {
                throw new RuleException("함께 낼 수 있는 카드는 마법 카드뿐입니다.");
            }
            validatePair(m, mc);
            switch (m.getEffect()) {
                case "BURN" -> {
                    if (!"SINGLE".equals(mc.getTargetType())) {
                        throw new RuleException("불태우기는 단일 대상 공격과만 함께 낼 수 있습니다.");
                    }
                    if (g.hand(target).isEmpty()) {
                        throw new RuleException("대상의 손패가 없어 불태우기를 낼 수 없습니다.");
                    }
                }
                case "CARD_SWAP" -> {
                    if (r.getSwapCardId() == null) {
                        throw new RuleException("카드 교환으로 줄 카드를 골라 주세요.");
                    }
                    long swapId = r.getSwapCardId();
                    if (swapId == main.gameCardId() || swapId == magic.gameCardId()) {
                        throw new RuleException("교환할 카드는 함께 내는 카드와 달라야 합니다.");
                    }
                    swap = findInHand(g, actor, swapId);
                    if (swap == null) {
                        throw new RuleException("교환할 카드가 손패에 없습니다.");
                    }
                    boolean partner = g.getPlayers().stream().anyMatch(p ->
                            p.isAlive() && p.getSeatNo() != actor && !g.hand(p.getSeatNo()).isEmpty());
                    if (!partner) {
                        throw new RuleException("손패가 있는 상대가 없어 카드 교환을 낼 수 없습니다.");
                    }
                }
                case "GOD_RECAST" -> {
                    if (!me.isGodUsed()) {
                        throw new RuleException("신의 재현은 신의 스킬을 쓴 뒤에만 낼 수 있습니다.");
                    }
                    if (r.isUseGod()) {
                        throw new RuleException("신의 스킬은 이미 사용했습니다.");
                    }
                    godSkillResolver.validate(g, actor, mc, r.getGodTargetSeat());
                    recast = true;
                }
                default -> { }
            }
        }
        if (r.getSwapCardId() != null && swap == null) {
            throw new RuleException("카드 교환 마법 없이 교환할 카드를 고를 수 없습니다.");
        }

        if (r.isUseGod()) {
            if (me.isGodUsed()) {
                throw new RuleException("신의 스킬은 게임당 한 번만 쓸 수 있습니다.");
            }
            godSkillResolver.validate(g, actor, mc, r.getGodTargetSeat());
        }
        boolean useGod = r.isUseGod() || recast;
        Integer godTarget = useGod && godSkillResolver.needsTarget(God.parse(me.getGod())) ? r.getGodTargetSeat() : null;
        return new Play(actor, main, magic, swap, target, useGod, godTarget);
    }

    /** 마법 카드의 pair_with와 메인 카드 종류 (자기 턴) */
    private static void validatePair(CardVO magic, CardVO main) throws RuleException {
        boolean ok = switch (String.valueOf(magic.getPairWith())) {
            case "ATTACK" -> CardRules.isAttack(main);
            // 피해반사는 막기 카드와만 쓴다 (방어 선택 단계)
            case "DEFENSE" -> CardRules.isArmor(main) && !"REFLECT".equals(magic.getEffect());
            case "ANY" -> CardRules.isMainCard(main);
            default -> false;
        };
        if (!ok) {
            throw new RuleException(magic.getName() + "은(는) " + main.getName() + "와(과) 함께 낼 수 없습니다.");
        }
    }

    // =====================================================================
    // 방어 선택
    // =====================================================================

    /** 공격 대상이 막기 또는 받기를 고른다. 모두 고르면 대기 중인 공격을 한꺼번에 적용한다. */
    public void respond(GameState g, RespondRequest r) throws RuleException {
        if (g.isFinished() || !"RESPONSE".equals(g.getPhase()) || g.getPending() == null) {
            throw new RuleException("지금은 방어 선택 단계가 아닙니다.");
        }
        Response response = g.getResponses().get(r.getSeat());
        if (response == null || !Response.WAITING.equals(response.getChoice())) {
            throw new RuleException("방어 선택 대상이 아니거나 이미 골랐습니다.");
        }
        int seat = r.getSeat();
        GamePlayerVO me = g.player(seat);
        if (r.isBlock()) {
            // 막기 카드가 둘이면 강철 방패를 먼저 쓴다
            CardInstance blockCard = g.hand(seat).stream().filter(c -> "BLOCK_DRAW".equals(c.card().getEffect()))
                    .findFirst().orElse(g.hand(seat).stream().filter(c -> "BLOCK".equals(c.card().getEffect()))
                            .findFirst().orElse(null));
            if (blockCard == null) {
                throw new RuleException("막기 카드가 없습니다.");
            }
            CardInstance magic = null;
            if (r.getMagicCardId() != null) {
                magic = findInHand(g, seat, r.getMagicCardId());
                if (magic == null || !CardRules.isMagic(magic.card())
                        || !"DEFENSE".equals(magic.card().getPairWith())
                        || !("REFLECT".equals(magic.card().getEffect()) || "DEF_UP".equals(magic.card().getEffect()))) {
                    throw new RuleException("막기와 함께 낼 수 있는 마법은 피해반사와 방어력 강화뿐입니다.");
                }
            }
            moveToDiscard(g, seat, blockCard);
            if (magic != null) {
                moveToDiscard(g, seat, magic);
            }
            if ("BLOCK_DRAW".equals(blockCard.card().getEffect())) {
                deckBuilder.draw(g, seat, blockCard.card().getEffectValue(), random);
            }
            response.setChoice(Response.BLOCK);
            response.setMagic(magic);
            g.getLogs().add(me.getNickname() + ": " + blockCard.card().getName() + "(으)로 막기"
                    + (magic != null ? " + " + magic.card().getName() : ""));
        } else {
            if (r.getMagicCardId() != null) {
                throw new RuleException("받기를 고를 때는 마법 카드를 낼 수 없습니다.");
            }
            response.setChoice(Response.TAKE);
            g.getLogs().add(me.getNickname() + ": 받기");
        }

        boolean waiting = g.getResponses().values().stream().anyMatch(x -> Response.WAITING.equals(x.getChoice()));
        if (waiting) {
            return;
        }
        PendingAttack attack = g.getPending();
        Map<Integer, Integer> hpBefore = snapshotHp(g);
        resolveAttack(g, attack);
        finishAction(g, attack.getAttackerSeat(), attack.isUseGod(), attack.getGodTargetSeat(), hpBefore);
    }

    /** 시간 초과 등으로 아직 고르지 않은 대상을 모두 받기로 처리한다 (9단계 타이머가 쓴다). */
    public void takeAllWaiting(GameState g) throws RuleException {
        List<Integer> waiting = new ArrayList<>();
        g.getResponses().forEach((seat, resp) -> {
            if (Response.WAITING.equals(resp.getChoice())) {
                waiting.add(seat);
            }
        });
        for (int seat : waiting) {
            RespondRequest r = new RespondRequest();
            r.setSeat(seat);
            r.setBlock(false);
            respond(g, r);
        }
    }

    // =====================================================================
    // 시간 초과 (9단계)
    // =====================================================================

    /**
     * 턴 시간 초과: 현재 차례 대신 손패의 메인 카드(공격·갑옷류·치유) 중 무작위 1장을 무작위 유효 대상에게 낸다 (5.9).
     * 마법 카드와 신의 스킬은 쓰지 않는다. 낼 메인 카드가 없으면 무작위 1장을 버리고 넘긴다.
     * 공격이면 사람이 낸 것과 같이 막기 카드 보유 대상의 방어 선택을 거친다.
     */
    public void autoPlay(GameState g) throws RuleException {
        int seat = g.getCurrentSeat();
        requireTurn(g, seat);
        List<CardInstance> hand = g.hand(seat);
        g.getLogs().add(g.player(seat).getNickname() + ": 시간 초과로 자동 제출");
        List<CardInstance> mains = hand.stream().filter(c -> CardRules.isMainCard(c.card())).toList();
        if (mains.isEmpty()) {
            if (hand.isEmpty()) {
                // 덱과 버린 더미가 모두 비어 손패가 없을 때
                endTurn(g);
                return;
            }
            discardAndPass(g, seat, hand.get(random.nextInt(hand.size())).gameCardId());
            return;
        }
        CardInstance main = mains.get(random.nextInt(mains.size()));
        PlayRequest r = new PlayRequest();
        r.setSeat(seat);
        r.setMainCardId(main.gameCardId());
        if (CardRules.isAttack(main.card()) && "SINGLE".equals(main.card().getTargetType())) {
            List<Integer> targets = new ArrayList<>();
            for (GamePlayerVO p : g.getPlayers()) {
                if (CardRules.isAliveOther(g, seat, p.getSeatNo())) {
                    targets.add(p.getSeatNo());
                }
            }
            r.setTargetSeat(targets.get(random.nextInt(targets.size())));
        }
        play(g, r);
    }

    /** 방어 선택 시간 초과: 아직 고르지 않은 대상을 받기로 처리한다 (5.5-6). */
    public void timeoutResponses(GameState g) throws RuleException {
        g.getLogs().add("방어 선택 시간이 지나 받기로 처리합니다.");
        takeAllWaiting(g);
    }

    // =====================================================================
    // 낼 수 있는 메인 카드가 없을 때
    // =====================================================================

    /** 메인 카드(공격·갑옷류·치유)가 하나도 없으면 막기·마법 카드 1장을 버리고 턴을 넘긴다 (5.3). */
    public void discardAndPass(GameState g, int seat, long gameCardId) throws RuleException {
        requireTurn(g, seat);
        if (g.hand(seat).stream().anyMatch(c -> CardRules.isMainCard(c.card()))) {
            throw new RuleException("낼 수 있는 카드가 있으면 버리고 넘길 수 없습니다.");
        }
        CardInstance card = findInHand(g, seat, gameCardId);
        if (card == null) {
            throw new RuleException("손패에 없는 카드입니다.");
        }
        moveToDiscard(g, seat, card);
        g.getLogs().add(g.player(seat).getNickname() + ": 낼 카드가 없어 1장을 버리고 넘김");
        endTurn(g);
    }

    // =====================================================================
    // 공격 적용
    // =====================================================================

    /** 대기 중인(또는 바로 적용할) 공격을 적용한다. 방어 선택 결과는 g.getResponses()에 있다. */
    private void resolveAttack(GameState g, PendingAttack attack) {
        CardVO card = attack.getCard().card();
        GamePlayerVO attacker = g.player(attack.getAttackerSeat());
        boolean aoe = !"SINGLE".equals(card.getTargetType());
        boolean pierce = hasMagic(attack, "PIERCE");
        int damage = GameConfig.scale(card.getPower(), g.getStartHp()) + attackBonus(g, attack, aoe);

        for (int seat : attackTargets(g, attack)) {
            GamePlayerVO target = g.player(seat);
            if (!target.isAlive()) {
                continue;
            }
            if (!pierce && target.isGuard()) {
                // 빛의 수호: 이 공격의 피해와 대상 효과를 받지 않고 수호가 사라진다
                target.setGuard(false);
                g.getLogs().add(target.getNickname() + ": 빛의 수호로 공격 무효");
                continue;
            }
            Response resp = g.getResponses().get(seat);
            if (resp != null && Response.BLOCK.equals(resp.getChoice())) {
                CardInstance magic = resp.getMagic();
                if (magic != null && "REFLECT".equals(magic.card().getEffect())) {
                    // 반사 피해는 공격이 아니라서 막을 수 없다. 실드는 먼저 흡수한다
                    CardRules.damage(attacker, damage);
                    g.getLogs().add(target.getNickname() + ": 피해반사 → " + attacker.getNickname() + "에게 " + damage);
                } else if (magic != null && "DEF_UP".equals(magic.card().getEffect())) {
                    CardRules.addShield(target, GameConfig.scale(magic.card().getPower(), g.getStartHp()));
                }
                continue;
            }
            int lost = CardRules.damage(target, damage);
            if ("DRAIN".equals(card.getEffect())) {
                CardRules.heal(attacker, lost, g.getStartHp());
            }
            if (hasMagic(attack, "BURN")) {
                burn(g, seat, attack.getMagic().card().getEffectValue());
            }
        }
        // 반전·건너뛰기는 막기와 상관없이 적용된다
        if ("REVERSE".equals(card.getEffect())) {
            turnManager.reverseDirection(g);
            g.getLogs().add("진행 방향이 바뀌었습니다.");
        }
        if (hasMagic(attack, "SKIP")) {
            for (int i = 0; i < attack.getMagic().card().getEffectValue(); i++) {
                turnManager.addSkip(g);
            }
        }
        g.setPending(null);
        g.getResponses().clear();
        g.setPhase("TURN");
    }

    /** 공격력 강화: 폭풍·화살비와 함께면 대상마다 절반(내림, 최소 1) */
    private static int attackBonus(GameState g, PendingAttack attack, boolean aoe) {
        if (!hasMagic(attack, "ATK_UP")) {
            return 0;
        }
        int bonus = GameConfig.scale(attack.getMagic().card().getPower(), g.getStartHp());
        return aoe ? Math.max(1, bonus / 2) : bonus;
    }

    /** 공격 대상 좌석: 단일이면 그 좌석, 폭풍·화살비면 자신 외 생존자 전원 */
    private static List<Integer> attackTargets(GameState g, PendingAttack attack) {
        List<Integer> targets = new ArrayList<>();
        if (attack.getTargetSeat() != null) {
            targets.add(attack.getTargetSeat());
            return targets;
        }
        for (GamePlayerVO p : g.getPlayers()) {
            if (p.isAlive() && p.getSeatNo() != attack.getAttackerSeat()) {
                targets.add(p.getSeatNo());
            }
        }
        return targets;
    }

    private static boolean hasMagic(PendingAttack attack, String effect) {
        return attack.getMagic() != null && effect.equals(attack.getMagic().card().getEffect());
    }

    // =====================================================================
    // 마법 효과
    // =====================================================================

    /** 카드 교환: 내가 고른 카드와 손패가 있는 무작위 상대의 무작위 카드를 맞바꾼다 */
    private void swapCards(GameState g, int actor, CardInstance mine) {
        List<Integer> candidates = new ArrayList<>();
        for (GamePlayerVO p : g.getPlayers()) {
            if (p.isAlive() && p.getSeatNo() != actor && !g.hand(p.getSeatNo()).isEmpty()) {
                candidates.add(p.getSeatNo());
            }
        }
        int partner = candidates.get(random.nextInt(candidates.size()));
        List<CardInstance> theirHand = g.hand(partner);
        CardInstance theirs = theirHand.remove(random.nextInt(theirHand.size()));
        g.hand(actor).remove(mine);
        theirHand.add(mine);
        g.hand(actor).add(theirs);
        // 카드 이름은 로그에 남기지 않는다
        g.getLogs().add(g.player(actor).getNickname() + "이(가) " + g.player(partner).getNickname() + "와(과) 카드를 교환했습니다.");
    }

    /** 체력 교환: 자신 외 무작위 생존자와 현재 HP를 맞바꾼다 (실드는 그대로) */
    private void swapHp(GameState g, int actor) {
        List<Integer> candidates = new ArrayList<>();
        for (GamePlayerVO p : g.getPlayers()) {
            if (p.isAlive() && p.getSeatNo() != actor) {
                candidates.add(p.getSeatNo());
            }
        }
        int partner = candidates.get(random.nextInt(candidates.size()));
        GamePlayerVO a = g.player(actor);
        GamePlayerVO b = g.player(partner);
        int hp = a.getHp();
        a.setHp(b.getHp());
        b.setHp(hp);
        g.getLogs().add(a.getNickname() + "이(가) " + b.getNickname() + "와(과) 체력을 교환했습니다.");
    }

    /** 불태우기: 대상 손패 무작위 count장을 버린 더미로 (모자라면 있는 만큼) */
    private void burn(GameState g, int seat, int count) {
        List<CardInstance> hand = g.hand(seat);
        int n = Math.min(count, hand.size());
        for (int i = 0; i < n; i++) {
            g.getDiscard().add(hand.remove(random.nextInt(hand.size())));
        }
        g.getLogs().add(g.player(seat).getNickname() + ": 손패 " + n + "장이 불탔습니다.");
    }

    // =====================================================================
    // 탈락·신의 스킬·드로우·다음 턴
    // =====================================================================

    /** 카드 효과 뒤의 공통 처리 */
    private void finishAction(GameState g, int actor, boolean useGod, Integer godTarget, Map<Integer, Integer> hpBefore) {
        processDeaths(g, hpBefore);
        if (g.isFinished()) {
            return;
        }
        if (useGod) {
            if (!g.player(actor).isAlive()) {
                // 공격자가 반사로 탈락하면 신의 스킬은 취소되고 소모되지 않는다
                g.getLogs().add(g.player(actor).getNickname() + "이(가) 탈락해 신의 스킬이 취소되었습니다.");
            } else {
                Map<Integer, Integer> beforeGod = snapshotHp(g);
                godSkillResolver.apply(g, actor, godTarget);
                // 신의 스킬로 탈락한 사람은 카드 효과로 탈락한 사람보다 높은 순위 (별도 탈락 처리)
                processDeaths(g, beforeGod);
                if (g.isFinished()) {
                    return;
                }
            }
        }
        if (g.player(actor).isAlive()) {
            deckBuilder.drawUpTo(g, actor, GameConfig.HAND_SIZE, random);
        }
        endTurn(g);
    }

    /** 다음 턴으로: 피로 피해로 탈락하면 그다음 사람으로, 손패가 0장이면 5장 보충 */
    private void endTurn(GameState g) {
        while (true) {
            turnManager.advance(g);
            GamePlayerVO p = g.player(g.getCurrentSeat());
            int fatigue = turnManager.fatigueDamage(g);
            if (fatigue > 0) {
                Map<Integer, Integer> hpBefore = snapshotHp(g);
                CardRules.damageIgnoringShield(p, fatigue);
                g.getLogs().add(p.getNickname() + ": 피로 피해 " + fatigue);
                processDeaths(g, hpBefore);
                if (g.isFinished()) {
                    return;
                }
                if (!p.isAlive()) {
                    continue;
                }
            }
            if (g.hand(p.getSeatNo()).isEmpty()) {
                deckBuilder.drawUpTo(g, p.getSeatNo(), GameConfig.HAND_SIZE, random);
            }
            return;
        }
    }

    /** HP 0 이하가 된 생존자를 탈락 처리하고 순위를 매긴다. 1명 이하가 남으면 게임 종료. */
    private void processDeaths(GameState g, Map<Integer, Integer> hpBefore) {
        int aliveBefore = g.aliveCount();
        List<Integer> dead = new ArrayList<>();
        for (GamePlayerVO p : g.getPlayers()) {
            if (p.isAlive() && p.getHp() <= 0) {
                dead.add(p.getSeatNo());
            }
        }
        if (dead.isEmpty()) {
            return;
        }
        for (int seat : dead) {
            GamePlayerVO p = g.player(seat);
            p.setAlive(false);
            p.setHp(0);
            p.setGuard(false);
            // 손패는 버린 더미로
            g.getDiscard().addAll(g.hand(seat));
            g.hand(seat).clear();
        }
        rankResolver.assign(g, dead, hpBefore, aliveBefore);
        for (int seat : dead) {
            g.getLogs().add(g.player(seat).getNickname() + " 탈락 (" + g.player(seat).getRankNo() + "등)");
        }
        Integer winner = rankResolver.assignWinner(g);
        if (winner != null) {
            g.setFinished(true);
            g.setWinnerSeat(winner);
            g.setPending(null);
            g.getResponses().clear();
            g.setPhase("TURN");
            g.getLogs().add(g.player(winner).getNickname() + " 승리!");
        }
    }

    // =====================================================================
    // 도우미
    // =====================================================================

    private static void requireTurn(GameState g, int seat) throws RuleException {
        if (g.isFinished()) {
            throw new RuleException("게임이 끝났습니다.");
        }
        if (!"TURN".equals(g.getPhase())) {
            throw new RuleException("방어 선택이 끝날 때까지 기다려 주세요.");
        }
        if (seat != g.getCurrentSeat() || !g.player(seat).isAlive()) {
            throw new RuleException("내 차례가 아닙니다.");
        }
    }

    private static CardInstance findInHand(GameState g, int seat, long gameCardId) {
        return g.hand(seat).stream().filter(c -> c.gameCardId() == gameCardId).findFirst().orElse(null);
    }

    private static boolean hasBlockCard(GameState g, int seat) {
        return g.hand(seat).stream().anyMatch(c -> CardRules.isBlock(c.card()));
    }

    private static void moveToDiscard(GameState g, int seat, CardInstance card) {
        g.hand(seat).remove(card);
        g.getDiscard().add(card);
    }

    private static Map<Integer, Integer> snapshotHp(GameState g) {
        Map<Integer, Integer> hp = new HashMap<>();
        for (GamePlayerVO p : g.getPlayers()) {
            hp.put(p.getSeatNo(), p.getHp());
        }
        return hp;
    }
}
