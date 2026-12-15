import {
  caretOffsetAfterDigits,
  countDigitsBeforeCaret,
  getAmountSeparators,
  parseAmountInput,
} from '@/components/fields/utils/formatted-amount';
import { computed, nextTick, onMounted, ref } from 'vue';


export interface AmountInputProps {
  modelValue?: number | null;
  label?: string;
  placeholder?: string;
  disabled?: boolean;
  errorMessage?: string;
  animateError?: boolean;
  embedded?: boolean;
  centered?: boolean;
  currencyCode?: string;
  autofocus?: boolean;
  maximumFractionDigits?: number;
}
export type AmountInputEvents = {
  'update:modelValue': [value: number | null];
  blur: [];
};
type AmountEmit = {(event:"update:modelValue",value:number|null):void;(event:"blur"):void};
export function useAmountInput(props:Readonly<AmountInputProps>,emit:AmountEmit){
const inputRef = ref<HTMLInputElement | null>(null);

// Tail the numeric model can't represent (trailing '.' or zeros, e.g. "1234.50") —
// keeps the input showing exactly what the user typed mid-edit.
const trailingFragment = ref<string>('');

// IDR-style numbers (20.000,50) independently of the browser's locale.
const separators = getAmountSeparators('id-ID');

// Locale grouping/decimal separators, matching the rest of the app's number rendering.
const formatter = computed(
  () =>
    new Intl.NumberFormat('id-ID', {
      maximumFractionDigits: props.maximumFractionDigits ?? 2,
      minimumFractionDigits: 0,
    }),
);

const formatNumber = (value: number): string => {
  if (Number.isNaN(value)) return '';
  return formatter.value.format(value);
};

const displayValue = computed(() => {
  if (props.modelValue === null || props.modelValue === undefined) return trailingFragment.value === '-' ? '-' : '';
  // fragment uses a canonical '.' — swap in the locale's decimal separator to match the formatter.
  const fragment = props.disabled ? '' : trailingFragment.value.replace('.', separators.decimal);
  return `${formatNumber(props.modelValue)}${fragment}`;
});

const onInput = (event: Event) => {
  const target = event.target as HTMLInputElement;
  const raw = target.value;
  const caretBefore = target.selectionStart ?? raw.length;
  const digitsBeforeCaret = countDigitsBeforeCaret({
    text: raw,
    caret: caretBefore,
    decimalSeparator: separators.decimal,
  });

  const { fragment, numeric } = parseAmountInput({
    raw,
    decimalSeparator: separators.decimal,
    groupSeparator: separators.group,
    maximumFractionDigits: props.maximumFractionDigits,
  });
  trailingFragment.value = fragment;

  if (numeric !== props.modelValue) {
    emit('update:modelValue', numeric);
  }

  // Format immediately on EACH keystroke, not after blur or the parent rerender.
  const formattedNow =
    numeric === null
      ? fragment === '-'
        ? '-'
        : ''
      : formatNumber(numeric) + fragment.replace('.', separators.decimal);
  target.value = formattedNow;
  const caretAfter = caretOffsetAfterDigits({
    text: formattedNow,
    digitCount: digitsBeforeCaret,
    decimalSeparator: separators.decimal,
  });
  target.setSelectionRange(caretAfter, caretAfter);

  nextTick(() => {
    const formatted = displayValue.value;
    const nextCaret = caretOffsetAfterDigits({
      text: formatted,
      digitCount: digitsBeforeCaret,
      decimalSeparator: separators.decimal,
    });
    inputRef.value?.setSelectionRange(nextCaret, nextCaret);
  });
};

onMounted(() => {
  // The transaction editor mounts while prepopulation can still disable the
  // amount field. Focusing a disabled input does nothing, but can force layout.
  const input = inputRef.value;
  if (props.autofocus && input && !input.disabled) input.focus();
});


return {inputRef,displayValue,onInput,focus:()=>inputRef.value?.focus(),select:()=>inputRef.value?.select()};
}
