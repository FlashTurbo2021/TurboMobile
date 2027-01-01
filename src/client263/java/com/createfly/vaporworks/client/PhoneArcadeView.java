package com.createfly.vaporworks.client;

import com.createfly.vaporworks.PhoneArcadeRace;
import com.createfly.vaporworks.PhoneCourier;
import com.createfly.vaporworks.PhoneGame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Scenes and onscreen cues for the pointer-controlled arcade games. */
final class PhoneArcadeView {
    private static final PhoneArcadeScene CITY = new PhoneArcadeScene("courier");
    private static final int LIGHT = 0xfff3f5ff;
    private static final int[] BUILDINGS = {0xffdd856d, 0xff7283b0, 0xff5b9c9b, 0xffcf90a0, 0xffe6b983};
    private static final double WAVE_SPACING = PhoneCourier.WAVE_SPACING;

    static void draw(GuiGraphicsExtractor graphics, PhoneGame game, PhoneArcadeInput.Bounds bounds, int record,
                     PhoneArcadeRace race, boolean orbit, boolean keyboard) {
        switch (game.kind) {
            case COURIER -> courier(graphics, bounds, game);
            case ORB_BURST -> PhoneOrbBurstView.draw(graphics, bounds, game.orbBurst, game.paused || game.over);
            case BIRD -> bird(graphics, bounds, game);
            default -> throw new IllegalArgumentException("No pointer arcade scene for " + game.kind);
        }
        int x = bounds.x(), y = bounds.y(), w = bounds.width(), h = bounds.height();
        int chipWidth = 82;
        if (game.orbBurst != null) {
            chip(graphics, x + 7, y + 7, Math.min(116, w - chipWidth - 20), "Волна " + game.orbBurst.wave() + " · " + game.score);
            chip(graphics, x + w - chipWidth - 7, y + 7, chipWidth, "Шары " + game.orbBurst.ammo());
        } else {
            chip(graphics, x + 7, y + 7, chipWidth, "Счёт " + game.score);
            String label = race == null ? "Рекорд " + Math.max(game.score, record) : race.secondsLeft() + " с";
            chip(graphics, x + w - chipWidth - 7, y + 7, chipWidth, label);
        }
        String controls = switch (game.kind) {
            case COURIER -> game.courier.started() ? "← полоса →     ↑ прыжок     ↓ подкат"
                    : keyboard ? "Enter · старт" : "Коснись трассы, чтобы начать";
            case ORB_BURST -> keyboard ? (orbit ? "Стрелки · вращение поля" : "← → прицел     Enter · пуск")
                    : orbit ? "Проведи, чтобы повернуть поле" : "Наведи и отпусти, чтобы запустить шар";
            case BIRD -> keyboard ? "↑ / Enter · взмах" : game.birdStarted ? "Касание · взмах" : "Коснись экрана для взлёта";
            default -> "";
        };
        if (!game.over && !game.paused) chip(graphics, x + 9, y + h - 26, w - 18, controls);
    }

    private static void chip(GuiGraphicsExtractor g, int x, int y, int w, String label) {
        PhoneButton.rounded(g, x,y,w,19,6,0xe719263e);
        PhoneTypography.centered(g, Minecraft.getInstance().font, label, x + w / 2, y + 4, 9, w - 10, LIGHT);
    }

    private static void courier(GuiGraphicsExtractor g, PhoneArcadeInput.Bounds bounds, PhoneGame game) {
        var courier = game.courier;
        var motion = courier.motion(game.paused || game.over);
        double runnerX = (motion.lane() - 1) * 1.86;
        CITY.start((float) (runnerX * .23), 2.74f, -3.72f, .24, 0xff668ad8, 0xffffcaa7, 0xffc28ab1);
        CITY.sun(306, 105, 69, 0xffffe8a4);
        for (double z = -3.45; z < 57; z += 3) {
            double end = z + 3;
            CITY.ground(-3.05,0,z,3.05,end,0xff3d4266);
            CITY.ground(-11,-.04,z,-3.05,end,0xff927589);
            CITY.ground(3.05,-.04,z,11,end,0xff927589);
            for (int side : new int[]{-1, 1}) {
                CITY.box(side * 3.13,0,z+1.5,.22,.11,3,0xffefb7a3);
                CITY.ground(side * 2.88 - .05,.007,z,side * 2.88 + .05,end,0xff53dfd1);
            }
        }
        double distance = motion.distance() * WAVE_SPACING;
        int tile = (int) Math.floor((distance - 3.3) / 2);
        for (int i = 0; i < 29; i++) {
            double z = (tile + i) * 2 - distance;
            if (z < -3.3) continue;
            for (double line : new double[]{-.93, .93}) CITY.ground(line-.035,.008,z,line+.035,z+1.05,0xffa4bad7);
            if (Math.floorMod(tile + i, 5) == 0) {
                for (int mark = -4; mark <= 4; mark++) CITY.ground(mark * .54-.13,.01,z,mark * .54+.13,z+.62,0xff667198);
            }
        }
        int block = (int) Math.floor(distance / 6);
        for (int i = -1; i < 11; i++) {
            double z = (block + i) * 6 - distance + 2.6;
            if (z < .8) continue;
            streetBlock(block + i, z, -1);
            streetBlock(block + i, z, 1);
        }
        for (int i = 0; i < PhoneCourier.VISIBLE_WAVES; i++) {
            var wave = courier.wave(i);
            double z = (i + 1 - motion.progress()) * WAVE_SPACING;
            for (int lane = 0; lane < PhoneCourier.LANES; lane++) {
                double x = (lane - 1) * 1.86;
                switch (wave.at(lane)) {
                    case CRATE -> crate(x,z);
                    case BARRIER -> barrier(x,z);
                    case VAN -> van(x,z);
                    case NONE -> {
                        if (lane == wave.parcelLane()) {
                            double lift = .47 + .10 * Math.sin(distance + i);
                            CITY.ground(x-.28,.012,z-.24,x+.28,z+.24,0xff4a777e);
                            CITY.box(x,lift,z,.55,.42,.49,0xff62eccb);
                            CITY.box(x,lift+.006,z-.25,.14,.42,.016,0xffffed9f);
                            CITY.box(x,lift+.422,z,.14,.025,.5,0xffffed9f);
                        }
                    }
                }
            }
        }
        double behind = -motion.progress() * WAVE_SPACING;
        var departed = courier.departedWave();
        if (departed != null && behind > -4) {
            for (int lane = 0; lane < PhoneCourier.LANES; lane++) {
                if (departed.at(lane) == PhoneCourier.Hazard.VAN) van((lane - 1) * 1.86, behind);
            }
        }
        runner(runnerX, motion, courier.floor());
        CITY.draw(g,bounds);
    }

    private static void streetBlock(int index, double z, int side) {
        int color = BUILDINGS[Math.floorMod(index * 3 + side, BUILDINGS.length)];
        int floors = 2 + Math.floorMod(index * 9 + side * 4, 4);
        double x = side * (5.0 + Math.floorMod(index + side, 3) * .28), height = 1.2 * floors;
        CITY.box(x,0,z,2.8,height,4.0,color);
        CITY.box(x,height,z,2.96,.14,4.12,0xff414666);
        for (int floor = 0; floor < floors; floor++) {
            double y = .37 + 1.2 * floor;
            for (int window = -1; window <= 1; window++) {
                int glass = Math.floorMod(index + floor + window, 4) == 0 ? 0xffffd990 : 0xff466184;
                CITY.box(x - side * 1.409,y,z + window * 1.05,.03,.62,.65,glass);
            }
            CITY.box(x-.67,y,z-2.013,.65,.62,.03,0xff576a90);
            CITY.box(x+.67,y,z-2.013,.65,.62,.03,0xffd2a581);
        }
        CITY.box(x - side * 1.32,1.08,z, .52,.14,2.6,0xfff1bea4);
        CITY.box(x - side * 1.52,1.20,z,.24,.22,1.44,(index & 1) == 0 ? 0xff78f4db : 0xffffb589);
        CITY.box(x - side * 1.648,1.26,z,.027,.063,.76,0xffffedc9);
        if ((index & 1) == 0) {
            CITY.box(side*3.48,0,z-1.42,.09,2.74,.09,0xff354572);
            CITY.box(side*3.27,2.62,z-1.42,.53,.12,.19,0xffa8f9e3);
        } else {
            CITY.box(side*3.75,0,z-2,.66,.28,.66,0xffaf7f8e);
            CITY.box(side*3.75,.28,z-2,.13,1.28,.13,0xff8a5955);
            CITY.sphere(side*3.75,1.64,z-2,.53,null,0xff5fae88,0xff75c59b);
        }
    }

    private static void crate(double x, double z) {
        CITY.box(x,0,z,1.08,.54,.73,0xffcf654e);
        CITY.box(x,.45,z,1.14,.11,.79,0xfff9ad55);
        CITY.box(x,.10,z-.373,.87,.10,.018,0xffffba67);
        for (double band : new double[]{-.33,.33}) CITY.box(x+band,0,z-.38,.08,.54,.03,0xff7d4a65);
    }

    private static void barrier(double x, double z) {
        for (double side : new double[]{-.70,.70}) CITY.box(x+side,0,z,.10,1.35,.27,0xffd27560);
        CITY.box(x,1.0,z,1.52,.24,.31,0xffffbd62);
        for (int mark = -2; mark <= 2; mark++) CITY.box(x+mark*.27,1.04,z-.16,.11,.15,.025,0xff944c70);
    }

    private static void van(double x, double front) {
        double length = PhoneCourier.VAN_LENGTH;
        double back = front - length, center = front - length / 2;
        double roof = PhoneCourier.VAN_ROOF;
        CITY.box(x,.19,center,1.48,roof-.25,length,0xff4ba9ac);
        CITY.box(x,.54,back-.006,1.24,.32,.018,0xff263c5c);
        CITY.box(x,.54,front+.006,1.24,.32,.018,0xff395d7e);
        CITY.box(x,.21,back,1.53,.14,.09,0xff373f62);
        CITY.box(x,.25,back-.052,.46,.13,.025,0xfface2d6);
        for (double side : new double[]{-.61,.61}) {
            CITY.box(x+side,.39,back-.024,.18,.16,.036,0xffff807a);
            CITY.box(x+side,.015,back+.55,.31,.32,.48,0xff282c4e);
            CITY.box(x+side,.015,front-.63,.31,.32,.48,0xff282c4e);
        }
        CITY.box(x,roof-.085,center,1.46,.085,length,0xffa6e2cb);
        for (double stripe : new double[]{back+.15,back+.30}) {
            CITY.ground(x-.56,roof+.002,stripe,x+.56,stripe+.058,0xffe6f4ce);
        }
    }

    private static void runner(double x, PhoneCourier.Motion motion, double floor) {
        double stride = Math.sin(motion.distance() * Math.TAU * 3.2);
        double lift = motion.height();
        boolean low = motion.sliding();
        double shoulder = low ? .46 : .83;
        double torsoZ = low ? .20 : -.04;
        if (floor == 0) CITY.ground(x-.41,.014,-.31,x+.43,.39,0xff2a314f);
        CITY.box(x, lift+shoulder, torsoZ,.58,low?.29:.48,low?.71:.37,0xfff59658);
        CITY.box(x, lift+shoulder+.08, torsoZ-.23,.40,.32,.23,0xff584579);
        CITY.box(x, lift+shoulder+.14, torsoZ-.35,.30,.11,.025,0xffb78df0);
        CITY.box(x, lift+shoulder+(low?.22:.47), torsoZ+(low?.44:.01),.38,.35,.34,0xffbc815d);
        CITY.box(x, lift+shoulder+(low?.45:.74), torsoZ+(low?.42:0),.43,.17,.41,0xff49d4c3);
        CITY.box(x, lift+shoulder+(low?.43:.72), torsoZ+(low?.21:-.23),.44,.07,.17,0xff50daae);
        for (int side : new int[]{-1,1}) {
            double footZ = low ? -.43 + side * .14 : stride * side * .23;
            double ankle = lift + (low ? .045 : .095 + Math.max(0,stride * side) * .16);
            CITY.box(x+side*.17,ankle,footZ,.19,low?.18:.67,.21,0xff33385c);
            CITY.box(x+side*.17,ankle-.043,footZ+.06,.23,.13,.35,0xfffcf2d9);
            CITY.box(x+side*.36,lift+shoulder+.015,torsoZ-footZ*.49,.14,.33,.19,0xffffb46c);
        }
    }

    private static void bird(GuiGraphicsExtractor g, PhoneArcadeInput.Bounds b, PhoneGame game) {
        int x = b.x(), y = b.y(), w = b.width(), h = b.height();
        g.enableScissor(x,y,x+w,y+h);
        g.fillGradient(x,y,x+w,y+h,0xff557fb4,0xfff1b689);
        PhoneButton.circle(g,x+w*68/100,y+h/8,42,0xffffdfab);
        for (int i = -1; i < 5; i++) {
            int xx = x + w * i / 4;
            PhoneButton.circle(g,xx,y+h*61/100+i%2*13,91,0xff7c84a8);
            PhoneButton.circle(g,xx+14,y+h*72/100+i%3*12,95,0xff496785);
        }
        double t = game.paused || game.over ? 1 : Math.clamp((System.nanoTime()-game.birdFrameAt)/50_000_000.0,0,1);
        int gate = x+(int)(w*(game.gatePreviousX+(game.gateX-game.gatePreviousX)*t));
        int half = (int)(h*.178), wide = Math.max(12,(int)(w*.16));
        gate(g, gate, y, h, y + (int)(game.gateY * h), half, wide);
        gate(g, gate + w * 116 / 100, y, h, y + (int)(game.nextGateY * h), half, wide);
        int birdY = y+(int)(h*(game.birdPreviousY+(game.birdY-game.birdPreviousY)*t));
        int birdX = x+(int)(w*.235);
        g.pose().pushMatrix();
        g.pose().translate(birdX,birdY);
        g.pose().rotate((float)Math.clamp((game.birdY-game.birdPreviousY)*8,-.4,.62));
        PhoneIcons.draw(g,"arcade/swift_sprite",0,0,Math.max(28,(int)(w*.20)),0xffffffff);
        g.pose().popMatrix();
        g.disableScissor();
    }

    private static void gate(GuiGraphicsExtractor g, int x, int y, int h, int gap, int half, int w) {
        g.fill(x,y,x+w,gap-half,0xff6a5477);
        g.fill(x,gap+half,x+w,y+h,0xff6a5477);
        g.fill(x+3,y,x+8,gap-half,0xff947289);
        g.fill(x+3,gap+half,x+8,y+h,0xff947289);
        g.fill(x-3,gap-half-6,x+w+3,gap-half,0xffe8b189);
        g.fill(x-3,gap+half,x+w+3,gap+half+6,0xffe8b189);
    }

    private PhoneArcadeView() {}
}
