import { Directive, ElementRef, forwardRef, inject } from '@angular/core';
import { ControlValueAccessor, NG_VALUE_ACCESSOR } from '@angular/forms';

/** Far above any balance, and still exact in a JavaScript number. */
const MAX_DIGITS = 13;

/**
 * Amount in reais, typed from the cents as in the usual banking apps: 1, 5, 0 shows R$ 1,50.
 * The value of the control is in cents, or null when it is empty or zero.
 */
@Directive({
  selector: 'input[appMoney]',
  host: {
    inputmode: 'numeric',
    autocomplete: 'off',
    '(input)': 'typed()',
    '(blur)': 'touched()',
  },
  providers: [
    { provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => MoneyInput), multi: true },
  ],
})
export class MoneyInput implements ControlValueAccessor {
  private readonly input = inject<ElementRef<HTMLInputElement>>(ElementRef).nativeElement;
  private readonly format = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
  private changed: (cents: number | null) => void = () => {};
  protected touched: () => void = () => {};

  protected typed(): void {
    const digits = this.input.value.replace(/\D/g, '').replace(/^0+/, '').slice(0, MAX_DIGITS);
    const cents = digits ? Number(digits) : null;
    this.writeValue(cents);
    this.changed(cents);
  }

  writeValue(cents: number | null): void {
    this.input.value = cents ? this.format.format(cents / 100) : '';
  }

  registerOnChange(changed: (cents: number | null) => void): void {
    this.changed = changed;
  }

  registerOnTouched(touched: () => void): void {
    this.touched = touched;
  }

  setDisabledState(disabled: boolean): void {
    this.input.disabled = disabled;
  }
}
