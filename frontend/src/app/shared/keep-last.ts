import { Signal, linkedSignal } from '@angular/core';

/** Keeps the last value while a new one loads or when it fails, so that the screen does not go blank. */
export function keepLast<T>(value: () => T | undefined): Signal<T | undefined> {
  return linkedSignal<T | undefined, T | undefined>({
    source: value,
    computation: (current, previous) => current ?? previous?.value,
  }).asReadonly();
}
