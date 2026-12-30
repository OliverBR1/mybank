import { Directive, ElementRef, afterNextRender, inject } from '@angular/core';

/** For the title of a step that replaces another: moves the focus there, so that screen readers announce it. */
@Directive({ selector: '[appFocusOnShow]', host: { tabindex: '-1' } })
export class FocusOnShow {
  constructor() {
    const element = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
    afterNextRender(() => element.focus());
  }
}
