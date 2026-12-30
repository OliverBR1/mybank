import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MoneyInput } from './money-input';

@Component({
  imports: [MoneyInput, ReactiveFormsModule],
  template: '<input appMoney [formControl]="control" />',
})
class Host {
  readonly control = new FormControl<number | null>(null);
}

describe('MoneyInput', () => {
  let control: FormControl<number | null>;
  let input: HTMLInputElement;

  beforeEach(async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    control = fixture.componentInstance.control;
    input = fixture.nativeElement.querySelector('input');
  });

  function type(text: string): string {
    input.value = text;
    input.dispatchEvent(new Event('input'));
    return input.value.replace(/\s/g, ' ');
  }

  it('fills in from the cents', () => {
    expect(type('1')).toBe('R$ 0,01');
    expect(type('R$ 0,015')).toBe('R$ 0,15');
    expect(type('R$ 1.500,257')).toBe('R$ 15.002,57');
    expect(control.value).toBe(1500257);
  });

  it('is empty when there is nothing but zeros', () => {
    type('5');
    expect(type('R$ 0,0')).toBe('');
    expect(control.value).toBeNull();
  });

  it('ignores digits that would lose precision', () => {
    type('99999999999991');
    expect(control.value).toBe(9999999999999);
  });

  it('shows a value set by the form', () => {
    control.setValue(15025);
    expect(input.value).toMatch(/^R\$\s150,25$/);
    control.reset();
    expect(input.value).toBe('');
  });
});
