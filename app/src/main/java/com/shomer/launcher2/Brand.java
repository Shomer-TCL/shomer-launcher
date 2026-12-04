package com.shomer.launcher2;

/** The tile colour and glyph of each Shomer app (mockup palette: muted deep tones). */
final class Brand {
    private Brand() {}

    static final class Mark {
        final char glyph;
        final int color;
        final String name;
        Mark(char g, int c, String n) { glyph = g; color = c; name = n; }
    }

    static Mark of(String pkg) {
        if (pkg == null) return null;
        switch (pkg) {
            case AppRules.PHONE: return new Mark(Icon.CALL, 0xFF239A5B, "Phone");
            case AppRules.MESSAGES: return new Mark(Icon.CHAT_BUBBLE, 0xFF2F74E0, "Messages");
            case AppRules.CONTACTS: return new Mark(Icon.PERSON, 0xFFC7782B, "Contacts");
            case "com.shomer.clock": return new Mark(Icon.SCHEDULE, 0xFF4C5BD4, "Clock");
            case "com.shomer.email": return new Mark(Icon.MAIL, 0xFF3577C8, "Email");
            case AppRules.CALENDAR: return new Mark(Icon.CALENDAR_MONTH, 0xFFC2453D, "Calendar");
            case "com.shomer.calculator": return new Mark(Icon.CALCULATE, 0xFF4A5668, "Calculator");
            case "com.shomer.camera": return new Mark(Icon.PHOTO_CAMERA, 0xFF3A4452, "Camera");
            case "com.shomer.gallery": return new Mark(Icon.PHOTO_LIBRARY, 0xFFA8457C, "Gallery");
            case "com.shomer.music": return new Mark(Icon.MUSIC_NOTE, 0xFFD0553A, "Music");
            case "com.shomer.recorder": return new Mark(Icon.MIC, 0xFFB23B4F, "Recorder");
            case "com.shomer.files": return new Mark(Icon.FOLDER, 0xFF2E8FA6, "Files");
            case "com.shomer.authenticator": return new Mark(Icon.PASSWORD, 0xFF5B4FC9, "Authenticator");
            case AppRules.STORE: return new Mark(Icon.STOREFRONT, 0xFF1E8C7E, "Store");
            case AppRules.SETTINGS: return new Mark(Icon.SETTINGS, 0xFF5E6B7E, "Settings");
            default: return null;
        }
    }
}
