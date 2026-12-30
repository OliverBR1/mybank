package com.techoliver.accounts.domain;

import java.util.List;

/** One page of the entries of an account, from the newest to the oldest. */
public record Statement(List<Item> items, long totalItems) {

    /** @param counterpart the other person in a transfer, or null when there is none */
    public record Item(Entry entry, MaskedName counterpart) {
    }
}
