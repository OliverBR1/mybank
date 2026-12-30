package com.techoliver.accounts.application.port.out;

import java.util.function.Supplier;

public interface UnitOfWork {

    /** Everything saved by the work is kept, or nothing is if it fails. Locks last until the end of the work. */
    <T> T run(Supplier<T> work);
}
