import { Component, computed, input } from '@angular/core';
import { MatIcon } from '@angular/material/icon';

/** A message that stays on the page. Errors are also announced by screen readers. */
@Component({
  selector: 'app-notice',
  imports: [MatIcon],
  host: { '[attr.role]': 'role()', '[class.error]': 'kind() === "error"' },
  template: `
    <mat-icon [svgIcon]="kind()" />
    <div><ng-content /></div>
  `,
  styles: `
    :host {
      display: flex;
      align-items: center;
      gap: 0.75rem;
      padding: 0.75rem 1rem;
      border-radius: var(--mat-sys-corner-medium);
      background: var(--mat-sys-surface-container);
      color: var(--mat-sys-on-surface);
      font: var(--mat-sys-body-medium);
    }

    :host(.error) {
      background: var(--mat-sys-error-container);
      color: var(--mat-sys-on-error-container);
    }

    mat-icon {
      flex: none;
    }

    div {
      flex: 1;
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 0.25rem 1rem;
    }
  `,
})
export class Notice {
  readonly kind = input<'info' | 'error'>('info');
  protected readonly role = computed(() => (this.kind() === 'error' ? 'alert' : 'status'));
}
