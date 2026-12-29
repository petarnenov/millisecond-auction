import { useState } from 'react';
import { validateStrategy, type ValidationReply } from '../api/strategyApi';
import { useSingleRequest } from './useSingleRequest';
import { validationText } from './validationText';

interface Checked {
  readonly code: string;
  readonly reply: ValidationReply;
}

export function ValidationPanel({ code }: { readonly code: string }) {
  const { running, run } = useSingleRequest();
  const [checked, setChecked] = useState<Checked>();

  function validate() {
    setChecked(undefined);
    run(
      () => validateStrategy(code),
      (reply) => {
        setChecked({ code, reply });
      },
    );
  }

  return (
    <section className="panel" aria-label="Validation">
      <button type="button" disabled={running} onClick={validate}>
        Validate
      </button>
      <p role="status">
        {checked?.code === code && validationText(checked.reply)}
      </p>
    </section>
  );
}
