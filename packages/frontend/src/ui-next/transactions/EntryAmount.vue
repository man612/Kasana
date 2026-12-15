<script setup lang="ts">
import FieldError from '@/components/fields/components/field-error.vue';
import {useAmountInput,type AmountInputProps,type AmountInputEvents} from '@/components/fields/use-amount-input';
const props=defineProps<AmountInputProps>();
const emit=defineEmits<AmountInputEvents>();
const {inputRef,displayValue,onInput,focus,select}=useAmountInput(props,emit);
defineExpose({focus,select});
</script>
<template>
 <div class="entry-amount">
  <span class="amount-label">{{label}}</span>
  <div class="amount-line" :data-error="Boolean(errorMessage)">
   <span class="amount-currency" aria-hidden="true">{{currencyCode==='IDR'?'Rp':currencyCode}}</span>
   <input ref="inputRef" :aria-label="label" type="text" inputmode="decimal" :value="displayValue" :placeholder="placeholder??'0'" :disabled="disabled" :autofocus="autofocus" autocomplete="off" spellcheck="false" :style="{width:'max(2ch, '+Math.max(2,displayValue.length+.5)+'ch)'}" @input="onInput" @blur="emit('blur')"/>
  </div>
  <FieldError :animated="animateError" :error-message="errorMessage"/>
 </div>
</template>
<style scoped>
.entry-amount{display:grid;justify-items:center;gap:2px;min-width:0}
.amount-label{font-size:var(--nx-type-caption);font-weight:400;color:var(--muted-foreground)}
.amount-line{display:flex;justify-content:center;align-items:baseline;gap:8px;min-width:0;width:100%}
.amount-currency{font-size:16px;font-weight:500;color:var(--muted-foreground);flex:none}
input{background:transparent;border:0;min-width:2ch;max-width:calc(100% - 48px);height:47px;font:500 var(--nx-type-amount)/1.2 var(--font-sans);font-variant-numeric:tabular-nums;letter-spacing:-.05em;color:var(--foreground);padding:0;outline:none;text-align:left;flex:0 1 auto}
input:focus-visible{outline:2px solid var(--ring);outline-offset:5px;border-radius:8px}
input:disabled{opacity:.6}
input::placeholder{color:var(--muted-foreground)}
.amount-line[data-error=true] input{color:var(--destructive)}
@media(max-width:359px){input{font-size:28px}}
</style>
