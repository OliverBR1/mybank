import { AbstractControl, FormGroup } from '@angular/forms';

/** The services check the fields. The forms only check whether they were filled in. */
export function errorText(control: AbstractControl): string {
  return control.hasError('server') ? control.getError('server') : 'Preencha este campo.';
}

/** Shows each message on its field, until the person changes it. */
export function showServerErrors(form: FormGroup, errors: Record<string, string>): void {
  for (const [field, message] of Object.entries(errors)) {
    const control = form.get(field);
    control?.setErrors({ server: message });
    control?.markAsTouched();
  }
}
