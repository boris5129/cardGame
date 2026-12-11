package com.cardbattle.game;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import com.cardbattle.dto.CardVO;
import com.cardbattle.dto.GamePlayerVO;

/**
 * 봇 판단 (5.10 봇 동작). 순수 로직이고, 결정한 내용은 사람과 같은 CardEffectResolver 검증을 거쳐 처리된다.
 * 다른 플레이어의 손패 내용은 보지 않는다 (손패 장수, HP, 실드, 생존 여부 같은 공개 정보만 쓴다).
 * HP 기준은 시작 HP 대비 비율이다.
 */
public class BotStrategy {

    /** 턴 결정: play가 있으면 카드를 내고, 없으면 discardCardId 카드를 버리고 넘긴다. 둘 다 없으면 손패가 없는 것. */
    public record TurnDecision(PlayRequest play, Long discardCardId) {
    }

    private final Random random;
    private final GodSkillResolver godSkillResolver = new GodSkillResolver();

    public BotStrategy(Random random) {
        this.random = random;
    }

    // =====================================================================
    // 턴 행동
    // =====================================================================

    public TurnDecision decideTurn(GameState g, int seat) {
        List<CardInstance> hand = g.hand(seat);
        List<CardInstance> mains = hand.stream().filter(c -> CardRules.isMainCard(c.card())).toList();
        if (mains.isEmpty()) {
            // 낼 메인 카드가 없으면 무작위 1장을 버리고 넘긴다
            return hand.isEmpty() ? new TurnDecision(null, null)
                    : new TurnDecision(null, hand.get(random.nextInt(hand.size())).gameCardId());
        }
        GamePlayerVO me = g.player(seat);
        List<GamePlayerVO> opps = opponents(g, seat);
        CardInstance main = null;
        Integer target = null;

        // 1. HP 40% 이하이고 치유 카드가 있으면 가장 회복량이 큰 치유
        if (atMost(g, me.getHp(), 40)) {
            main = maxPower(mains.stream().filter(c -> CardRules.isHeal(c.card())).toList());
        }
        // 2. 실드 0이고 HP 60% 이하이며 갑옷류가 있으면 실드량이 가장 큰 갑옷
        if (main == null && me.getShield() == 0 && atMost(g, me.getHp(), 60)) {
            main = maxPower(mains.stream().filter(c -> CardRules.isArmor(c.card())).toList());
        }
        // 3. 생존 상대 3명 이상이고 폭풍·화살비가 있으면 폭풍 > 화살비 (피해량 순)
        if (main == null && opps.size() >= 3) {
            main = maxPower(mains.stream().filter(c -> isAoe(c.card())).toList());
        }
        // 4. 공격 카드가 있으면 HP가 가장 낮은 상대에게
        if (main == null) {
            List<CardInstance> weapons = mains.stream().filter(c -> isSingleAttack(c.card(), "NONE")).toList();
            List<CardInstance> drains = mains.stream().filter(c -> isSingleAttack(c.card(), "DRAIN")).toList();
            List<CardInstance> reverses = mains.stream().filter(c -> isSingleAttack(c.card(), "REVERSE")).toList();
            if (atMost(g, me.getHp(), 70) && !drains.isEmpty()) {
                main = maxPower(drains);
            } else if (!weapons.isEmpty()) {
                main = maxPower(weapons);
            } else if (!drains.isEmpty()) {
                main = maxPower(drains);
            } else if (!reverses.isEmpty()) {
                main = maxPower(reverses);
            }
            if (main != null) {
                target = lowestHp(opps).getSeatNo();
            }
        }
        // 5. 그 외에는 낼 수 있는 메인 카드 중 무작위 (단일 공격이면 무작위 생존 상대)
        if (main == null) {
            main = mains.get(random.nextInt(mains.size()));
            if (isSingleAttack(main.card(), null)) {
                target = opps.get(random.nextInt(opps.size())).getSeatNo();
            }
        }

        PlayRequest r = new PlayRequest();
        r.setSeat(seat);
        r.setMainCardId(main.gameCardId());
        r.setTargetSeat(target);
        chooseMagic(g, seat, main, target, r);
        if (r.getMagicCardId() == null || !"GOD_RECAST".equals(findCard(hand, r.getMagicCardId()).card().getEffect())) {
            Integer godTarget = godDecision(g, seat, main.card(), false);
            if (godTarget != null) {
                r.setUseGod(true);
                r.setGodTargetSeat(godTarget >= 0 ? godTarget : null);
            }
        }
        return new TurnDecision(r, null);
    }

    /** 메인 카드와 짝이 맞는 마법 1장을 고른다. 조건이 맞는 첫 번째 (5.10 순서) */
    private void chooseMagic(GameState g, int seat, CardInstance main, Integer target, PlayRequest r) {
        GamePlayerVO me = g.player(seat);
        CardVO mc = main.card();
        List<CardInstance> hand = g.hand(seat);
        List<CardInstance> magics = hand.stream().filter(c -> CardRules.isMagic(c.card())).toList();
        if (magics.isEmpty()) {
            return;
        }
        boolean attack = CardRules.isAttack(mc);
        List<GamePlayerVO> targets = attack ? attackTargets(g, seat, mc, target) : List.of();

        // 공격력 강화: 더하면 죽일 수 있을 때 (가장 작은 것), 아니면 손패 5장일 때 가장 작은 것
        if (attack) {
            List<CardInstance> ups = sortedByPower(magics, "ATK_UP", true);
            if (!ups.isEmpty()) {
                int base = GameConfig.scale(mc.getPower(), g.getStartHp());
                for (CardInstance up : ups) {
                    int bonus = GameConfig.scale(up.card().getPower(), g.getStartHp());
                    int total = base + (isAoe(mc) ? Math.max(1, bonus / 2) : bonus);
                    boolean kills = targets.stream().anyMatch(t -> {
                        int life = t.getHp() + t.getShield();
                        return base < life && life <= total;
                    });
                    if (kills) {
                        r.setMagicCardId(up.gameCardId());
                        return;
                    }
                }
                if (hand.size() == GameConfig.HAND_SIZE) {
                    r.setMagicCardId(ups.get(0).gameCardId());
                    return;
                }
            }
            // 관통: 대상 손패 4장 이상 또는 대상 HP 40% 이하
            CardInstance pierce = first(magics, "PIERCE");
            if (pierce != null && targets.stream().anyMatch(t ->
                    g.hand(t.getSeatNo()).size() >= 4 || atMost(g, t.getHp(), 40))) {
                r.setMagicCardId(pierce.gameCardId());
                return;
            }
        }
        // 방어력 강화: 갑옷류를 낼 때 실드 5 이하면 가장 큰 것
        if (CardRules.isArmor(mc) && me.getShield() <= 5) {
            List<CardInstance> ups = sortedByPower(magics, "DEF_UP", false);
            if (!ups.isEmpty()) {
                r.setMagicCardId(ups.get(0).gameCardId());
                return;
            }
        }
        if (attack) {
            // 불태우기: 단일 공격이고 대상 손패 4장 이상
            CardInstance burn = first(magics, "BURN");
            if (burn != null && target != null && g.hand(target).size() >= 4) {
                r.setMagicCardId(burn.gameCardId());
                return;
            }
            // 속박: 내 HP 40% 이하 또는 생존자 2명
            CardInstance skip = first(magics, "SKIP");
            if (skip != null && (atMost(g, me.getHp(), 40) || g.aliveCount() == 2)) {
                r.setMagicCardId(skip.gameCardId());
                return;
            }
        }
        // 카드 교환: 남은 손패 중 가장 쓸모 없는 카드를 준다 (마땅한 카드가 없으면 쓰지 않음)
        CardInstance swapMagic = first(magics, "CARD_SWAP");
        if (swapMagic != null) {
            boolean partner = opponents(g, seat).stream().anyMatch(p -> !g.hand(p.getSeatNo()).isEmpty());
            CardInstance give = uselessCard(hand, main, swapMagic);
            if (partner && give != null) {
                r.setMagicCardId(swapMagic.gameCardId());
                r.setSwapCardId(give.gameCardId());
                return;
            }
        }
        // 체력 교환: 내 HP 25% 이하
        CardInstance hpSwap = first(magics, "HP_SWAP");
        if (hpSwap != null && atMost(g, me.getHp(), 25)) {
            r.setMagicCardId(hpSwap.gameCardId());
            return;
        }
        // 신의 재현: 신의 스킬을 이미 썼고 이번 카드로 스킬 조건이 맞을 때
        CardInstance recast = first(magics, "GOD_RECAST");
        if (recast != null && me.isGodUsed()) {
            Integer godTarget = godDecision(g, seat, mc, true);
            if (godTarget != null) {
                r.setMagicCardId(recast.gameCardId());
                r.setGodTargetSeat(godTarget >= 0 ? godTarget : null);
            }
        }
    }

    /** 카드 교환으로 줄 카드: 막기 카드 2장 이상이면 여분(방패 먼저), 아니면 마법, 아니면 가장 약한 공격 */
    private static CardInstance uselessCard(List<CardInstance> hand, CardInstance main, CardInstance swapMagic) {
        List<CardInstance> rest = new ArrayList<>(hand);
        rest.remove(main);
        rest.remove(swapMagic);
        List<CardInstance> blocks = rest.stream().filter(c -> CardRules.isBlock(c.card()))
                .sorted(Comparator.comparing(c -> "BLOCK_DRAW".equals(c.card().getEffect()))).toList();
        if (blocks.size() >= 2) {
            return blocks.get(0);
        }
        CardInstance magic = rest.stream().filter(c -> CardRules.isMagic(c.card())).findFirst().orElse(null);
        if (magic != null) {
            return magic;
        }
        return rest.stream().filter(c -> CardRules.isAttack(c.card()))
                .min(Comparator.comparingInt(c -> c.card().getPower())).orElse(null);
    }

    // =====================================================================
    // 신의 스킬
    // =====================================================================

    /**
     * 이 카드와 함께 신의 스킬을 쓸지 정한다. 쓰지 않으면 null, 쓰면 대상 좌석(대상이 필요 없으면 -1).
     * recast면 신의 재현으로 다시 쓰는 경우라 이미 썼는지 확인하지 않는다.
     */
    private Integer godDecision(GameState g, int seat, CardVO main, boolean recast) {
        GamePlayerVO me = g.player(seat);
        God god = God.parse(me.getGod());
        if (god == null || (!recast && me.isGodUsed()) || !godSkillResolver.matches(god, main)) {
            return null;
        }
        List<GamePlayerVO> opps = opponents(g, seat);
        int start = g.getStartHp();
        boolean late = g.aliveCount() == 2;   // 후반: 맞는 카드를 낼 때 조건 없이 쓴다
        switch (god) {
            case FIRE -> {
                GamePlayerVO killable = killable(opps, GameConfig.scale(GameConfig.GOD_FIRE_DAMAGE, start));
                if (killable != null) {
                    return killable.getSeatNo();
                }
                return late || g.getTurnNo() >= 4 ? lowestHp(opps).getSeatNo() : null;
            }
            case DARK -> {
                if (!late && !atMost(g, me.getHp(), 70)) {
                    return null;
                }
                GamePlayerVO killable = killable(opps, GameConfig.scale(GameConfig.GOD_DARK_DAMAGE, start));
                return (killable != null ? killable : lowestHp(opps)).getSeatNo();
            }
            case WATER -> {
                return late || atMost(g, me.getHp(), 40) ? -1 : null;
            }
            case EARTH -> {
                return late || (me.getShield() == 0 && atMost(g, me.getHp(), 50)) ? -1 : null;
            }
            case LIGHT -> {
                boolean ok = (atMost(g, me.getHp(), 60) && opps.size() >= 3) || atMost(g, me.getHp(), 30);
                return late || ok ? -1 : null;
            }
            case WIND -> {
                int dmg = GameConfig.scale(GameConfig.GOD_WIND_DAMAGE, start);
                boolean noStorm = g.hand(seat).stream().noneMatch(c -> isAoe(c.card()) && "폭풍".equals(c.card().getName()));
                long kills = opps.stream().filter(p -> p.getHp() + p.getShield() <= dmg).count();
                return late || (opps.size() >= 3 && noStorm) || kills >= 2 ? -1 : null;
            }
            default -> {
                return null;
            }
        }
    }

    // =====================================================================
    // 방어 선택
    // =====================================================================

    /** 단일 공격이면 막기 카드가 있을 때 항상 막기, 폭풍·화살비는 HP 50% 이하일 때만 막기 */
    public RespondRequest decideResponse(GameState g, int seat) {
        RespondRequest r = new RespondRequest();
        r.setSeat(seat);
        PendingAttack attack = g.getPending();
        List<CardInstance> hand = g.hand(seat);
        boolean hasBlock = hand.stream().anyMatch(c -> CardRules.isBlock(c.card()));
        if (attack == null || !hasBlock) {
            return r;
        }
        GamePlayerVO me = g.player(seat);
        boolean block = isAoe(attack.getCard().card()) ? atMost(g, me.getHp(), 50) : true;
        if (!block) {
            return r;
        }
        r.setBlock(true);
        // 피해반사가 있으면 함께, 없으면 방어력 강화가 있고 실드 5 이하일 때 가장 큰 것
        CardInstance reflect = first(hand, "REFLECT");
        if (reflect != null) {
            r.setMagicCardId(reflect.gameCardId());
        } else if (me.getShield() <= 5) {
            List<CardInstance> ups = sortedByPower(hand, "DEF_UP", false);
            if (!ups.isEmpty()) {
                r.setMagicCardId(ups.get(0).gameCardId());
            }
        }
        return r;
    }

    // =====================================================================
    // 도우미
    // =====================================================================

    /** value가 시작 HP의 percent% 이하인가 */
    private static boolean atMost(GameState g, int value, int percent) {
        return value * 100 <= g.getStartHp() * percent;
    }

    private static List<GamePlayerVO> opponents(GameState g, int seat) {
        return g.getPlayers().stream().filter(p -> p.isAlive() && p.getSeatNo() != seat).toList();
    }

    /** HP가 가장 낮은 상대 (동률이면 무작위) */
    private GamePlayerVO lowestHp(List<GamePlayerVO> opps) {
        int min = opps.stream().mapToInt(GamePlayerVO::getHp).min().orElse(0);
        List<GamePlayerVO> lowest = opps.stream().filter(p -> p.getHp() == min).toList();
        return lowest.get(random.nextInt(lowest.size()));
    }

    /** HP+실드가 피해 이하인 상대 중 HP가 가장 낮은 사람. 없으면 null */
    private GamePlayerVO killable(List<GamePlayerVO> opps, int damage) {
        List<GamePlayerVO> list = opps.stream().filter(p -> p.getHp() + p.getShield() <= damage).toList();
        return list.isEmpty() ? null : lowestHp(list);
    }

    private static List<GamePlayerVO> attackTargets(GameState g, int seat, CardVO main, Integer target) {
        if (target != null) {
            return List.of(g.player(target));
        }
        return isAoe(main) ? opponents(g, seat) : List.of();
    }

    private static boolean isAoe(CardVO c) {
        return CardRules.isAttack(c) && "ALL_OTHERS".equals(c.getTargetType());
    }

    /** 단일 공격 카드인가. effect가 null이 아니면 그 효과인 것만 */
    private static boolean isSingleAttack(CardVO c, String effect) {
        return CardRules.isAttack(c) && "SINGLE".equals(c.getTargetType()) && (effect == null || effect.equals(c.getEffect()));
    }

    private static CardInstance maxPower(List<CardInstance> cards) {
        return cards.stream().max(Comparator.comparingInt(c -> c.card().getPower())).orElse(null);
    }

    private static List<CardInstance> sortedByPower(List<CardInstance> cards, String effect, boolean ascending) {
        Comparator<CardInstance> byPower = Comparator.comparingInt(c -> c.card().getPower());
        return cards.stream().filter(c -> CardRules.isMagic(c.card()) && effect.equals(c.card().getEffect()))
                .sorted(ascending ? byPower : byPower.reversed()).toList();
    }

    private static CardInstance first(List<CardInstance> cards, String effect) {
        return cards.stream().filter(c -> CardRules.isMagic(c.card()) && effect.equals(c.card().getEffect()))
                .findFirst().orElse(null);
    }

    private static CardInstance findCard(List<CardInstance> hand, long gameCardId) {
        return hand.stream().filter(c -> c.gameCardId() == gameCardId).findFirst().orElse(null);
    }
}
