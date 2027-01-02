package com.thinkoff.tensorfold;

/** Modes of the same tool disclosure, in tap order. */
enum ToolDisplay {
    COLLAPSED, FORMATTED, RAW;

    static ToolDisplay fromPreferences(boolean expanded, boolean raw) {
        return !expanded ? COLLAPSED : raw ? RAW : FORMATTED;
    }

    ToolDisplay next() {
        switch (this) {
            case COLLAPSED: return FORMATTED;
            case FORMATTED: return RAW;
            default: return COLLAPSED;
        }
    }
}
