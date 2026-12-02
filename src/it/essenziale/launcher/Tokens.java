package it.essenziale.launcher;

/**
 * Token di −minus: generato dal design system «−minus» (tokens.json). Non modificare a mano:
 * si cambia il token nel design system e si rigenera. Zero dipendenze, nessuna libreria.
 */
public final class Tokens {
    private Tokens() {}

    // Colori: {chiaro, scuro}
    public static final String[] BG = {"#F3F1EB", "#121211"};  // oggi U.BG
    public static final String[] SURFACE_1 = {"#FBFAF6", "#252523"};  // oggi U.SURFACE
    public static final String[] SURFACE_2 = {"#E7E4DB", "#34332F"};  // oggi U.CHIP
    public static final String[] INK = {"#171716", "#E9E7E1"};  // oggi U.INK
    public static final String[] INK_MUTED = {"#5C5A55", "#A19F98"};  // oggi U.MUTED
    public static final String[] INK_HINT = {"#6E6B64", "#969590"};  // oggi U.HINT
    public static final String[] ON_INK = {"#F3F1EB", "#121211"};  // oggi U.BG
    public static final String[] LINE = {"#D8D5CC", "#3E3D39"};  // oggi U.LINE
    public static final String[] OUTLINE = {"#8A877F", "#7B7A74"};  // oggi U.BORDER
    public static final String[] BADGE = {"#DEDBD1", "#46453F"};  // oggi U.BADGE
    public static final String[] URGENT = {"#B3261E", "#F2766B"};  // oggi U.URGENT
    public static final String[] ALERT = {"#A4461C", "#E39A72"};  // oggi U.ALERT
    public static final String[] PAUSE_BG = {"#121211", "#121211"};  // oggi U.DARK
    public static final String[] PAUSE_INK = {"#E9E7E1", "#E9E7E1"};  // oggi U.ON_DARK
    public static final String[] PAUSE_MUTED = {"#A19F98", "#A19F98"};  // oggi U.ON_DARK_MUTED
    public static final String[] PAUSE_SURFACE = {"#302F2C", "#302F2C"};

    // Testo: dimensione in sp, interlinea in sp; SERIF = Literata, SANS = Atkinson Hyperlegible
    public static final float DISPLAY_SP = 34f, DISPLAY_LH = 40f;  // serif 500 · oggi U.title(…, 34)
    public static final float HEADLINE_SP = 28f, HEADLINE_LH = 34f;  // serif 500 · oggi U.title(…, 28)
    public static final float TITLE_SP = 22f, TITLE_LH = 28f;  // serif 500 · oggi U.title(…, 22)
    public static final float TIME_SP = 16f, TIME_LH = 24f;  // serif 400 · oggi U.title(…, 16)
    public static final float TITLE_SM_SP = 17f, TITLE_SM_LH = 24f;  // sans 700 · oggi U.text(…, 17, …, true)
    public static final float BODY_SP = 16f, BODY_LH = 24f;  // sans 400 · oggi U.text(…, 16)
    public static final float BODY_SM_SP = 14f, BODY_SM_LH = 20f;  // sans 400 · oggi U.text(…, 14) e 15
    public static final float LABEL_SP = 16f, LABEL_LH = 24f;  // sans 700 · oggi U.text(…, 16, …, true)
    public static final float CAPTION_SP = 13f, CAPTION_LH = 18f;  // sans 400 · oggi U.text(…, 12/13)
    public static final float OVERLINE_SP = 12f, OVERLINE_LH = 16f;  // sans 700 · oggi U.label(…)

    // Spazi (dp)
    public static final int SPACE_1 = 4;
    public static final int SPACE_2 = 8;
    public static final int SPACE_3 = 12;
    public static final int SPACE_4 = 16;
    public static final int SPACE_5 = 20;
    public static final int SPACE_6 = 24;
    public static final int SPACE_8 = 32;
    public static final int SPACE_12 = 48;

    // Raggi (dp)
    public static final int RADIUS_SM = 8;
    public static final int RADIUS_MD = 16;
    public static final int RADIUS_LG = 24;
    public static final int RADIUS_XL = 28;
    public static final int RADIUS_FULL = 999;

    // Misure (dp)
    public static final int TOUCH_MIN = 48, ROW_1 = 56, ROW_2 = 72, BUTTON_H = 52, ICON = 24;

    // Durate (ms): le stesse di MotionLogic
    public static final int DUR_RAPIDO = 180, DUR_BASE = 400, DUR_LENTO = 720;
}
