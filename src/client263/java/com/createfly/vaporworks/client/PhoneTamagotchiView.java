package com.createfly.vaporworks.client;

import com.createfly.vaporworks.PocketPet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** An original pocket toy shell with a pixel LCD and three physical-looking keys. */
final class PhoneTamagotchiView {
    private static final int LCD_INK = 0xff26473a;
    private static final int LCD_DIM = 0xff83996b;
    private static final int[] KEY_X = {81, 128, 175};
    private static final String[] PET = {
            "..##.....##..", ".####...####.", "..#########..", ".###########.", "#############",
            "##.#######.##", "##.#######.##", "#############", ".####...####.", "..#########..",
            "...#######...", "...##...##..."
    };

    record Layout(int x, int y, int size) {
        int atX(int pixel) { return x + size * pixel / 256; }
        int atY(int pixel) { return y + size * pixel / 256; }
        int keyX(int index) { return atX(KEY_X[index]); }
        int keyY() { return atY(193); }
        int keyWidth() { return Math.max(12, size * 41 / 256); }
        int keyHeight() { return Math.max(10, size * 34 / 256); }
    }

    static Layout layout(int x, int y, int width, int space) {
        int size = Math.max(28, Math.min(210, Math.min(width, space - 34)));
        return new Layout(x + (width - size) / 2, y, size);
    }

    static void draw(GuiGraphicsExtractor graphics, Layout toy, PocketPet.Needs needs, boolean shared, long now) {
        var font = Minecraft.getInstance().font;
        PhoneIcons.draw(graphics,"arcade/pet_device",toy.x + toy.size / 2,toy.y + toy.size / 2,toy.size,-1);
        int left = toy.atX(70), right = toy.atX(186), top = toy.atY(70), bottom = toy.atY(157);
        if (right - left < 16 || bottom - top < 12) return;
        graphics.enableScissor(left,top,right,bottom);
        int pixel = Math.max(1, (bottom - top - 4) / 15);
        int center = (left + right) / 2;
        boolean sleepy = needs.energy() < 30;
        boolean blink = sleepy || now % 2350 < 160;
        int offset = sleepy || now % 1250 < 620 ? 0 : pixel;
        int startX = center - 13 * pixel / 2, startY = (top + bottom) / 2 - 5 * pixel - offset;
        drawPet(graphics, startX, startY, pixel, blink, needs, now);
        int level = 1 + needs.bond() / 10;
        if (toy.size >= 126) {
            PhoneTypography.left(graphics,font,shared ? "ВМЕСТЕ" : "Ур. " + level,left+3,top+2,7,right-left-6,LCD_INK);
            if (sleepy) PhoneTypography.left(graphics,font,"zZ",right-15,top+7,8,12,LCD_INK);
        }
        graphics.disableScissor();
        if (!shared && toy.size >= 112) {
            String[] labels = {"Еда","Игра","Сон"};
            for (int i = 0; i < labels.length; i++) PhoneTypography.centered(graphics,font,labels[i],toy.keyX(i),
                    toy.atY(212),7,toy.keyWidth(),0xffe6f4f1);
        }
    }

    private static void drawPet(GuiGraphicsExtractor g, int x, int y, int pixel, boolean blink, PocketPet.Needs needs, long now) {
        for (int row = 0; row < PET.length; row++) for (int col = 0; col < PET[row].length(); col++) {
            boolean eye = (col == 2 || col == 10) && (row == 5 || row == 6);
            boolean mouth = row == 8 && col >= 5 && col <= 7;
            if (PET[row].charAt(col) == '#' || eye && blink && row == 5 || mouth && needs.mood() < 35) {
                g.fill(x+col*pixel,y+row*pixel,x+(col+1)*pixel,y+(row+1)*pixel,LCD_INK);
            }
        }
        if (needs.bond() >= 10) g.fill(x+6*pixel,y+2*pixel,x+7*pixel,y+3*pixel,LCD_DIM);
        int tailY = y + (now % 660 < 330 ? 7 : 8) * pixel;
        g.fill(x+12*pixel,tailY,x+15*pixel,tailY+pixel,LCD_INK);
        g.fill(x+14*pixel,tailY-pixel,x+15*pixel,tailY,LCD_INK);
        g.fill(x-pixel,y+13*pixel,x+14*pixel,y+14*pixel,LCD_DIM);
    }

    private PhoneTamagotchiView() {}
}
