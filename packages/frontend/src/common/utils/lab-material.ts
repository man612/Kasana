import { ref } from 'vue';

export const MATERIAL_OPTIONS = ['solid', 'soft-edge', 'frosted', 'polished'] as const;
export type LabMaterial = typeof MATERIAL_OPTIONS[number];
// New approved default; do not inherit the previous experimental preset.
const key = 'lajur-design-lab-material-v2';
const stored = (() => {
  try { return localStorage.getItem(key); } catch { return null; }
})();
export const labMaterial = ref<LabMaterial>(MATERIAL_OPTIONS.find((value) => value === stored) ?? 'soft-edge');
export function setLabMaterial(value: LabMaterial) {
  labMaterial.value = value;
  document.documentElement.dataset.lajurMaterial = value;
  try { localStorage.setItem(key, value); } catch { /* Visual preference is optional. */ }
}
setLabMaterial(labMaterial.value);
