package com.example.slavery.entity;

/** Режим поведения раба. Переключается Shift+ПКМ пустой рукой. */
public enum SlaveMode {
    IDLE,   // стоит на месте
    FOLLOW, // следует за хозяином
    FARM,   // собирает созревший урожай и пересаживает
    CHOP,   // рубит брёвна
    MINE;   // добывает руду

    public boolean isWork() {
        return this == FARM || this == CHOP || this == MINE;
    }

    public SlaveMode next() {
        SlaveMode[] all = values();
        return all[(ordinal() + 1) % all.length];
    }

    public String translationKey() {
        return "mode.slavery." + name().toLowerCase();
    }

    public static SlaveMode byName(String name) {
        for (SlaveMode m : values()) {
            if (m.name().equals(name)) {
                return m;
            }
        }
        return IDLE;
    }
}
