<script setup lang="ts">
import JournalRowContent from './JournalRowContent.vue';
import {transactionRowDefaults,type TransactionRowProps,type TransactionRowEvents} from '@/components/transactions-list/use-transaction-row-presentation';
defineOptions({inheritAttrs:false});
const props=withDefaults(defineProps<TransactionRowProps>(),transactionRowDefaults);
const emit=defineEmits<TransactionRowEvents>();
</script>
<template>
 <JournalRowContent :key="props.tx.id+':'+props.tx.transferNature" v-bind="{...$attrs,...props}"
   @record-click="emit('record-click',$event)" @selection-change="emit('selection-change',$event)"/>
</template>
