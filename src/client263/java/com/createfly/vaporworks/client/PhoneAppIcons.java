package com.createfly.vaporworks.client;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
/** Complete, filtered icon tiles shared by launcher, drag preview and marketplace. */
final class PhoneAppIcons {
    static final Set<String> APPS=Set.of("solitaire","durak","doom","music","youtube","tiktok","browser","phone","max","contacts","gallery","settings","shop","market","discs","casino","telegram","vpn","navigator","blockblast","tetris","snake","mines","2048","sudoku","dino");
    private static final Set<String> LAUNCHER_ART = Set.of("courier", "orb_burst", "bird", "pocketpet",
            "tictactoe", "battleship", "chess", "colorcards", "four", "solitaire", "durak", "blockblast",
            "tetris", "snake", "mines", "2048", "sudoku", "dino", "clock", "ideas", PhoneAccessoryEditor.APP);
    static String pack(String device){return switch(device){case "handset_007"->"hyper";case "handset_006"->"oxygen";case "handset_003"->"pixel";case "handset_001","handset_005","handset_004","handset_008","handset_013"->"ios";default->"oneui";};}
    static void draw(GuiGraphicsExtractor g,String device,String icon,int color,int x,int y,int size,boolean hover){
        draw(g, device, icon, color, x, y, size, hover, 1);
    }

    static void draw(GuiGraphicsExtractor g, String device, String icon, int color, int x, int y, int size,
                     boolean hover, float opacity) {
        int tint = fade(-1, opacity);
        int container = fade(PhoneButton.iconContainerColor, opacity);
        int ink = fade(PhoneButton.iconInkColor, opacity);
        int highlight = fade(0x22ffffff, opacity);
        color = fade(color, opacity);
        if (icon.equals("neftgames")) {
            boolean monochrome = PhoneButton.monochromeIcons;
            int radius = device.equals("windows_phone") ? 1 : size / 4;
            PhoneButton.rounded(g, x, y, size, size, radius,
                    monochrome ? container : fade(0xff171615, opacity));
            PhoneIcons.draw(g, monochrome ? "neftgames_pixel" : "neftgames_splash",
                    x + size / 2, y + size / 2, size * 4 / 5,
                    monochrome ? ink : tint);
            if (hover) PhoneButton.rounded(g, x, y, size, size, radius, highlight);
            return;
        }
        String art = switch (icon) {
            case "courierrace" -> "courier";
            case "petroom" -> "pocketpet";
            case "bubbles" -> "orb_burst";
            default -> icon;
        };
        boolean customTile = LAUNCHER_ART.contains(art);
        if (customTile || icon.equals("twitch") || icon.equals("kick")) {
            boolean mono = PhoneButton.monochromeIcons;
            if (mono) PhoneButton.rounded(g, x, y, size, size, size * 18 / 64, container);
            PhoneIcons.draw(g, (customTile ? "arcade/launcher/" : "arcade/") + art + (mono ? "_glyph" : ""),
                    x + size / 2, y + size / 2, size, mono ? ink : tint);
            if (hover) PhoneButton.rounded(g, x, y, size, size, size * 15 / 64, highlight);
            return;
        }
        if(icon.equals(FoxMobileApp.ID)){
            Identifier tile=FoxMobileApp.tile();
            if(tile!=null)
                g.blit(RenderPipelines.GUI_TEXTURED,tile,x,y,0,0,size,size,1,1,1,1,tint);
            else{
                PhoneButton.rounded(g,x,y,size,size,size/3,color);
                PhoneIcons.draw(g,"phone",x+size/2,y+size/2,size*2/3,tint);
            }
            return;
        }
        if (device.equals("windows_phone") || device.equals("mi_color")) {
            int radius = device.equals("windows_phone") ? 1 : size / 4;
            int tile = PhoneButton.monochromeIcons ? container : color;
            PhoneButton.rounded(g, x, y, size, size, radius, tile);
            PhoneIcons.draw(g, icon, x + size / 2, y + size / 2, size * 2 / 3,
                    PhoneButton.monochromeIcons ? ink : tint);
            if (hover) PhoneButton.rounded(g, x, y, size, size, radius, highlight);
            return;
        }
        String pack=pack(device);if(pack.equals("pixel")&&!PhoneButton.monochromeIcons)pack="pixel_color";
        if (icon.equals("max") && !PhoneButton.monochromeIcons) {
            int tile = fade(pack.equals("ios") ? 0xff161d33 : pack.startsWith("pixel") ? 0xff23365e : 0xff1a253e, opacity);
            if (pack.startsWith("pixel")) PhoneButton.circle(g, x, y, size, tile);
            else PhoneButton.rounded(g, x, y, size, size, size * 18 / 64, tile);
            PhoneIcons.draw(g, "max", x + size / 2, y + size / 2, size * 3 / 4, tint);
            if (hover) PhoneButton.rounded(g, x, y, size, size, size * 18 / 64, highlight);
            return;
        }
        if (PhoneButton.monochromeIcons && APPS.contains(icon)) {
            PhoneButton.rounded(g, x, y, size, size, size * 18 / 64, container);
            String glyph = switch (icon) {
                case "doom", "shop", "settings", "max" -> icon + "_pixel";
                default -> icon;
            };
            PhoneIcons.draw(g, glyph, x + size / 2, y + size / 2, size * 3 / 4, ink);
        } else if (APPS.contains(icon)) {
            g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath("vaporworks",
                    "textures/gui/phone/packs/" + pack + "/" + icon + ".png"), x, y, 0, 0, size, size, 256, 256, 256, 256, tint);
        } else {
            if (pack.equals("pixel")) PhoneButton.circle(g, x, y, size, color);
            else PhoneButton.rounded(g, x, y, size, size, size / 3, color);
            PhoneIcons.draw(g, icon, x + size / 2, y + size / 2, size * 2 / 3, tint);
        }
        if (hover && PhoneButton.monochromeIcons) {
            PhoneButton.rounded(g, x, y, size, size, size * 18 / 64, highlight);
        } else if (hover && APPS.contains(icon)) {
            g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath("vaporworks",
                    "textures/gui/phone/packs/" + pack + "/hover_" + icon + ".png"),
                    x, y, 0, 0, size, size, 256, 256, 256, 256, highlight);
        }
    }

    private static int fade(int color, float opacity) {
        return Math.round((color >>> 24) * opacity) << 24 | color & 0x00ffffff;
    }

    private PhoneAppIcons(){}
}
