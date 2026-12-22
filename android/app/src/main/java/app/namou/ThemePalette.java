package app.namou;

final class ThemePalette {
    final int bg, surface, surface2, text, muted, accent, gold, line;
    private ThemePalette(boolean light, boolean shadow) {
        if (shadow) {
            bg = light ? 0xffedf1ff : 0xff090d1d;
            surface = light ? 0xfffafbff : 0xff11182d;
            surface2 = light ? 0xffe0e7fb : 0xff1b2643;
            text = light ? 0xff172242 : 0xffe7edff;
            muted = light ? 0xff495b80 : 0xffa0afd0;
            accent = light ? 0xff2851a3 : 0xff87caff;
            gold = light ? 0xff795600 : 0xffe8b04b;
            line = light ? 0xffcad5ee : 0xff344264;
            return;
        }
        bg = light ? 0xfff4f6f1 : 0xff0b0f0d;
        surface = light ? 0xffffffff : 0xff131a16;
        surface2 = light ? 0xffeef1ea : 0xff1b231e;
        text = light ? 0xff171b15 : 0xffedeee9;
        muted = light ? 0xff6b7268 : 0xff8e978f;
        accent = light ? 0xff34764a : 0xff7cc576;
        gold = light ? 0xff805700 : 0xffe8b04b;
        line = light ? 0xffdce2d8 : 0xff303b32;
    }
    static ThemePalette of(boolean light) { return new ThemePalette(light, false); }
    static ThemePalette of(boolean light, boolean shadow) { return new ThemePalette(light, shadow); }
}
