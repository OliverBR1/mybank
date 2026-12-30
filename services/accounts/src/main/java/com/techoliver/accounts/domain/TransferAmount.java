package com.techoliver.accounts.domain;

import java.math.BigDecimal;

/** At least one cent and never a fraction of a cent. The only upper limit is the balance. */
public record TransferAmount(BigDecimal value) {

    private static final BigDecimal MINIMUM = new BigDecimal("0.01");
    private static final int DECIMALS = 2;
    /** What fits in NUMERIC(19,2). Also keeps a number such as 1e999999999 from using up the memory. */
    private static final int MAX_INTEGER_DIGITS = 17;

    public TransferAmount {
        if (value == null || value.compareTo(MINIMUM) < 0 || value.stripTrailingZeros().scale() > DECIMALS) {
            throw new IllegalArgumentException("Informe um valor a partir de R$ 0,01, com até duas casas decimais.");
        }
        if ((long) value.precision() - value.scale() > MAX_INTEGER_DIGITS) {
            throw new IllegalArgumentException("Informe um valor menor.");
        }
        value = value.setScale(DECIMALS);
    }
}
