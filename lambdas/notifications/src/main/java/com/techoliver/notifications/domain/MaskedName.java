package com.techoliver.notifications.domain;

/** Enough to recognize someone without revealing the full name, such as "Maria S." for Maria da Silva. */
public record MaskedName(String value) {

    public static MaskedName of(String fullName) {
        var names = fullName.strip().split("\\s+");
        if (names.length == 1) {
            return new MaskedName(names[0]);
        }
        var initial = Character.toString(names[names.length - 1].codePointAt(0));
        return new MaskedName(names[0] + " " + initial + ".");
    }
}
