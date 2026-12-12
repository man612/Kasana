import { format, set } from 'date-fns';
import { ref } from 'vue';

import {
  type FieldCalendarBounds,
  formatFieldDate,
  isFieldDateWithinBounds,
  parseFieldDate,
  parseFieldTime,
} from './date-field-value';

type InlineDateField = {
  modelValue?: Date;
  mode: 'date' | 'dateTime';
  showWeekday: boolean;
  calendarOptions?: FieldCalendarBounds;
};

export function readTypedTime(event: Event): string {
  const input = event.target as HTMLInputElement;
  const digits = input.value.replace(/\D/g, '').slice(0, 4);
  const value = digits.length > 2 ? `${digits.slice(0, 2)}:${digits.slice(2)}` : digits;
  if (input.value !== value) input.value = value;
  return value;
}

/** Direct inputs own their visible drafts; the host controls reconciliation with the open calendar. */
export function useDateFieldInlineDraft({
  readField,
  isDialogOpen,
  commit,
}: {
  readField: () => InlineDateField;
  isDialogOpen: () => boolean;
  commit: (date: Date) => void;
}) {
  const toDisplayInput = (date: Date) => formatFieldDate({ date, showWeekday: readField().showWeekday });
  const modelValue = readField().modelValue;
  const inputValue = ref(modelValue ? toDisplayInput(modelValue) : '');
  const timeValue = ref(modelValue ? format(modelValue, 'HH:mm') : '');

  const parseInput = ({ value }: { value: string }) => {
    const { showWeekday, mode, modelValue: current } = readField();
    return parseFieldDate({ value, showWeekday, mode, modelValue: current });
  };
  const isWithinCalendarBounds = (value: Date | null) => isFieldDateWithinBounds(value, readField().calendarOptions);

  const syncCommittedValue = (value: Date | undefined) => {
    inputValue.value = value ? toDisplayInput(value) : '';
    timeValue.value = value ? format(value, 'HH:mm') : '';
  };

  const handleLocalInputUpdate = (event: Event) => {
    const inputVal = (event.target as HTMLInputElement).value;

    // Always update the displayed input value so user can see what they're typing
    inputValue.value = inputVal;

    // Only emit the date if it's a valid date string
    const date = inputVal ? parseInput({ value: inputVal }) : null;
    if (
      !isDialogOpen() &&
      date &&
      isWithinCalendarBounds(date) &&
      date.getTime() !== readField().modelValue?.getTime()
    ) {
      commit(date);
    }
    // For invalid intermediate states, don't emit anything
    // This prevents validation errors during typing
  };

  const handleBlur = (event: Event) => {
    if (isDialogOpen()) return;
    const inputVal = (event.target as HTMLInputElement).value;

    // On blur, validate the final input value
    const date = inputVal ? parseInput({ value: inputVal }) : null;
    if (date && isWithinCalendarBounds(date)) {
      if (date.getTime() !== readField().modelValue?.getTime()) commit(date);
    } else if (inputVal) {
      // Invalid date - revert to last valid value
      const current = readField().modelValue;
      inputValue.value = current ? toDisplayInput(current) : '';
    }
    // If empty, keep it empty
  };

  const handleTimeTyping = (event: Event) => {
    timeValue.value = readTypedTime(event);
  };

  const commitTimeInput = () => {
    const nextTime = parseFieldTime(timeValue.value);
    if (isDialogOpen()) return;
    const current = readField().modelValue;
    if (nextTime) {
      const base = current ?? new Date();
      if (current && timeValue.value === format(base, 'HH:mm')) return;
      commit(set(base, { ...nextTime, seconds: 0, milliseconds: 0 }));
    } else timeValue.value = current ? format(current, 'HH:mm') : '';
  };

  return {
    inputValue,
    timeValue,
    handleLocalInputUpdate,
    handleBlur,
    handleTimeTyping,
    commitTimeInput,
    syncCommittedValue,
  };
}
