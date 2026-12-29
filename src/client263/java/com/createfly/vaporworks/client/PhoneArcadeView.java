package com.createfly.vaporworks.client;

import com.createfly.vaporworks.PhoneArcadeRace;
import com.createfly.vaporworks.PhoneCourier;
import com.createfly.vaporworks.PhoneGame;
import com.createfly.vaporworks.PhoneMarbles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Scenes and onscreen cues for the pointer-controlled arcade games. */
final class PhoneArcadeView {
    private static final PhoneArcadeScene CITY = new PhoneArcadeScene("courier");
    private static final PhoneArcadeScene TRAY = new PhoneArcadeScene("marbles");
    private static final int LIGHT = 0xfff3f5ff;
    private static final int[] BUILDINGS = {0xffdd856d, 0xff7283b0, 0xff5b9c9b, 0xffcf90a0, 0xffe6b983};
    private static final int[] BALLS = {0xfff29956, 0xff5bc4ff, 0xffc88aff};
    private static final int[] STRIPES = {0xffffe8b3, 0xffb7fff2, 0xffffc5ef};
    private static final double WAVE_SPACING = 10;

    static void draw(GuiGraphicsExtractor graphics, PhoneGame game, PhoneArcadeInput.Bounds bounds, int record,
                     PhoneArcadeRace race, boolean orbit) {
        switch (game.kind) {
            case COURIER -> courier(graphics, bounds, game);
            case MARBLES -> marbles(graphics, bounds, game);
            case BIRD -> bird(graphics, bounds, game);
            default -> throw new IllegalArgumentException("No pointer arcade scene for " + game.kind);
        }
        int x = bounds.x(), y = bounds.y(), w = bounds.width(), h = bounds.height();
        int chipWidth = 82;
        chip(graphics, x + 7, y + 7, chipWidth, game.marbles != null ? "Доставлено " + game.score + "/3" : "Счёт " + game.score);
        if (game.marbles == null) {
            String label = race == null ? "Рекорд " + Math.max(game.score, record)
                    : race.hasBot() ? "Бот " + race.botScore() + " · " + race.secondsLeft() + " с" : race.secondsLeft() + " с";
            chip(graphics, x + w - chipWidth - 7, y + 7, chipWidth, label);
        }
        String controls = switch (game.kind) {
            case COURIER -> game.courier.started() ? "← полоса →     ↑ прыжок     ↓ подкат" : "Коснись трассы, чтобы начать";
            case MARBLES -> orbit ? "Проведи, чтобы повернуть лабиринт" : "Наклони поле и закати шары в лунку";
            case BIRD -> game.birdStarted ? "Касание · взмах" : "Коснись экрана для взлёта";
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
        runner(runnerX, motion);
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

    private static void van(double x, double z) {
        CITY.box(x,.19,z+.55,1.42,1.42,2.3,0xff4ba9ac);
        CITY.box(x,.42,z-.68,1.41,.84,.42,0xff66c9ca);
        CITY.box(x,.97,z-.90,1.16,.33,.06,0xff314e76);
        CITY.box(x,.21,z-.93,1.49,.14,.09,0xff373f62);
        for (double side : new double[]{-.61,.61}) {
            CITY.box(x+side,.51,z-.92,.21,.15,.048,0xffffe8ad);
            CITY.box(x+side,.015,z-.53,.31,.32,.48,0xff282c4e);
            CITY.box(x+side,.015,z+1.21,.31,.32,.48,0xff282c4e);
        }
        CITY.box(x,1.61,z+.53,1.25,.126,2.14,0xffa6e2cb);
    }

    private static void runner(double x, PhoneCourier.Motion motion) {
        double stride = Math.sin(motion.distance() * Math.TAU * 3.2);
        double lift = motion.height();
        boolean low = motion.sliding();
        double shoulder = low ? .46 : .83;
        double torsoZ = low ? .20 : -.04;
        CITY.ground(x-.41,.014,-.31,x+.43,.39,0xff2a314f);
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

    private static void marbles(GuiGraphicsExtractor g, PhoneArcadeInput.Bounds bounds, PhoneGame game) {
        var marbles = game.marbles;
        double pitch = marbles.viewPitch();
        TRAY.start(0,(float) (Math.sin(pitch)*7.5),(float) (-Math.cos(pitch)*7.5),pitch,0xff51476b,0xff283a51,0xff29384a);
        TRAY.sun(218,294,212,0xff52647c);
        TRAY.board(marbles.yaw(),marbles.tiltX(),marbles.tiltZ());
        double w = PhoneMarbles.HALF_WIDTH, h = PhoneMarbles.HALF_DEPTH;
        TRAY.box(0,-.35,0,2*w+.42,.32,2*h+.44,0xff26364e);
        TRAY.box(0,-.15,0,2*w+.28,.15,2*h+.32,0xff445c6f);
        for (int row = 0; row < 8; row++) for (int col = 0; col < 7; col++) {
            TRAY.ground(col*2*w/7-w,.003,row*2*h/8-h,(col+1)*2*w/7-w,(row+1)*2*h/8-h,
                    ((row+col)&1)==0?0xff4f777e:0xff4b717a);
        }
        for (int side : new int[]{-1,1}) {
            TRAY.box(w*side,.0,0,.19,.32,2*h+.17,0xff8e699a);
            TRAY.box(0,.0,h*side,2*w+.17,.32,.19,0xff8e699a);
            TRAY.box(w*side,.325,0,.07,.025,2*h+.09,0xffcf9ab7);
            TRAY.box(0,.325,h*side,2*w+.09,.025,.07,0xffcf9ab7);
        }
        double gx = PhoneMarbles.GOAL_X, gz = PhoneMarbles.GOAL_Z;
        TRAY.cylinder(gx,.005,gz,.50,.032,0xff253b5a);
        TRAY.ring(gx,.039,gz,.48,.56,0xff81efd2);
        TRAY.ring(gx,.040,gz,.21,.23,0xff5f968f);
        for (var peg : marbles.pegs()) {
            TRAY.cylinder(peg.x(),0,peg.z(),peg.radius(),.26,0xffcb896d);
            TRAY.cylinder(peg.x(),.259,peg.z(),peg.radius()*.86,.075,0xffffc192);
            TRAY.ring(peg.x(),.336,peg.z(),peg.radius()*.51,peg.radius()*.60,0xff946883);
        }
        double fraction = marbles.fraction(game.paused || game.over);
        for (var ball : marbles.marbles()) {
            if (ball.home()) continue;
            double x = ball.x(fraction), z = ball.z(fraction);
            TRAY.cylinder(x,.006,z,PhoneMarbles.RADIUS*1.04,.002,0xff385963);
            TRAY.sphere(x,PhoneMarbles.RADIUS+.012,z,PhoneMarbles.RADIUS,ball.roll(),BALLS[ball.color()],STRIPES[ball.color()]);
        }
        TRAY.draw(g,bounds);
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
