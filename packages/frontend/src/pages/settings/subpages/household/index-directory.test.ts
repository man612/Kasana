import {
  cancelShareInvitation,
  createShareInvitation,
  leaveShare,
  listSentShareInvitations,
  listShareMembers,
  listSharedWithMe,
  resendShareInvitation,
  revokeShareMember,
  updateShareMember,
  type InvitationListItem,
  type ShareMemberRow,
  type SharedWithMeRow,
} from '@/api/share';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const/vue-query';
import {
  type RecordId,
  RESOURCE_TYPES,
  SHARE_INVITATION_STATUSES,
  SHARE_PERMISSIONS,
  TRANSACTIONS_WRITE_SCOPES,
} from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { nextTick, reactive, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import HouseholdSettings from './index.vue';

const mocks = vi.hoisted(() => ({
  userStore: vi.fn(),
  copy: vi.fn(),
  complete: vi.fn(),
  notify: vi.fn(),
  error: vi.fn(),
}));
vi.mock('@/api/share', () => ({
  listShareMembers: vi.fn(),
  listSharedWithMe: vi.fn(),
  listSentShareInvitations: vi.fn(),
  createShareInvitation: vi.fn(),
  revokeShareMember: vi.fn(),
  cancelShareInvitation: vi.fn(),
  resendShareInvitation: vi.fn(),
  updateShareMember: vi.fn(),
  leaveShare: vi.fn(),
}));
vi.mock('@/stores/user', () => ({ useUserStore: mocks.userStore }));
vi.mock('@/stores/onboarding', () => ({ useOnboardingStore: () => ({ completeTask: mocks.complete }) }));
vi.mock('@/composable/use-copy-invite-link', () => ({ useCopyInviteLink: () => ({ copyInviteLink: mocks.copy }) }));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addSuccessNotification: mocks.notify, addErrorNotification: mocks.error }),
}));
vi.mock('@/components/demo/demo-restricted.vue', () => ({
  default: { template: '<slot />' },
}));
vi.mock('@/components/common/responsive-alert-dialog.vue', () => ({
  default: {
    props: ['open', 'confirmLabel', 'confirmDisabled'],
    emits: ['confirm', 'update:open'],
    template: `<div v-if="open" role="alertdialog">
      <slot name="title" /><slot name="description" />
      <button :disabled="confirmDisabled" @click="$emit('confirm')">{{ confirmLabel }}</button>
      <button @click="$emit('update:open', false)">Cancel confirmation</button>
    </div>`,
  },
}));
vi.mock('@/components/fields/input-field.vue', () => ({
  default: {
    props: ['modelValue', 'type', 'label'],
    emits: ['update:modelValue'],
    template: `<input :aria-label="label" :type="type" :value="modelValue"
      @input="$emit('update:modelValue', $event.target.value)" />`,
  },
}));
vi.mock('@/components/fields/select-field.vue', () => ({
  default: {
    props: ['modelValue', 'values', 'label'],
    emits: ['update:modelValue'],
    template: `<select :aria-label="label" :value="modelValue?.value"
      @change="$emit('update:modelValue', values.find((item) => item.value === $event.target.value))">
      <option v-for="item in values" :key="item.value" :value="item.value">{{ item.label }}</option>
    </select>`,
  },
}));

const householdOwner = { id: 71, username: 'owner-fixture', avatar: null };
const memberWriter = { id: 72, username: 'writer-fixture', avatar: null };
const memberReader = { id: 73, username: 'reader-fixture', avatar: null };
const ownerOther = { id: 81, username: 'joined-owner', avatar: null };
const ownHouseholdId = String(householdOwner.id);
const otherHouseholdId = String(ownerOther.id);

const members: ShareMemberRow[] = [
  {
    user: memberWriter,
    role: 'recipient',
    permission: SHARE_PERMISSIONS.write,
    policy: { transactionsWriteScope: TRANSACTIONS_WRITE_SCOPES.own },
    acceptedAt: '2026-01-02',
    shareId: 'writer-share',
  },
  {
    user: householdOwner,
    role: 'owner',
    permission: SHARE_PERMISSIONS.manage,
    policy: null,
    acceptedAt: null,
    shareId: null,
  },
  {
    user: memberReader,
    role: 'recipient',
    permission: SHARE_PERMISSIONS.read,
    policy: null,
    acceptedAt: '2026-01-03',
    shareId: 'reader-share',
  },
];

const key = (n: number) => `00000000-0000-4000-8000-${String(n).padStart(12, '0')}` as RecordId;
function invite(n: number, overrides: Partial<InvitationListItem> = {}): InvitationListItem {
  const date = new Date('2026-01-01T00:00:00Z');
  return {
    id: key(n),
    ownerUserId: householdOwner.id,
    inviteeEmail: `fixture-${n}@example.invalid`,
    inviteeUserId: null,
    resourceType: RESOURCE_TYPES.household,
    resourceId: ownHouseholdId,
    resourceName: null,
    permission: SHARE_PERMISSIONS.write,
    policy: { transactionsWriteScope: TRANSACTIONS_WRITE_SCOPES.all },
    token: `synthetic-non-credential-${n}`,
    status: SHARE_INVITATION_STATUSES.pending,
    expiresAt: new Date('2026-12-01T00:00:00Z'),
    acceptedAt: null,
    declinedAt: null,
    revokedAt: null,
    resendCount: 0,
    recentResendsAt: [],
    createdAt: date,
    updatedAt: date,
    owner: householdOwner,
    invitee: null,
    emailConfigured: true,
    ...overrides,
  };
}

const manual = invite(1, { emailConfigured: false });
const email = invite(2, { permission: SHARE_PERMISSIONS.read });
const sent = [
  manual,
  invite(3, { resourceType: RESOURCE_TYPES.account }),
  invite(4, { resourceId: otherHouseholdId }),
  invite(5, { status: SHARE_INVITATION_STATUSES.accepted }),
  email,
];

const incoming: SharedWithMeRow[] = [
  {
    shareId: 'personal-account',
    resourceType: RESOURCE_TYPES.account,
    owner: ownerOther,
    resourceId: 'personal-id',
    resourceName: 'Shared Account Fixture',
    permission: SHARE_PERMISSIONS.write,
    policy: null,
    acceptedAt: '2026-01-02',
    accessSource: 'share',
  },
  {
    shareId: 'household-grant',
    resourceType: RESOURCE_TYPES.household,
    owner: ownerOther,
    resourceId: otherHouseholdId,
    resourceName: null,
    permission: SHARE_PERMISSIONS.read,
    policy: null,
    acceptedAt: '2026-01-01',
    accessSource: 'household',
  },
];

const disposers: Array<() => void> = [];
beforeEach(() => vi.resetAllMocks());
afterEach(() => disposers.splice(0).forEach((dispose) => dispose()));

async function fixture() {
  const userStore = reactive({ user: ref<{ id: number } | null>(householdOwner), isDemo: ref(false) });
  mocks.userStore.mockReturnValue(userStore);
  vi.mocked(listShareMembers).mockResolvedValue({
    resourceType: RESOURCE_TYPES.household,
    resourceId: ownHouseholdId,
    resourceName: 'Own Fixture',
    members,
  });
  vi.mocked(listSharedWithMe).mockResolvedValue(incoming);
  vi.mocked(listSentShareInvitations).mockResolvedValue(sent);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  const wrapper = mount(HouseholdSettings, {
    attachTo: document.body,
    global: {
      plugins: [
        [VueQueryPlugin, { queryClient: client }],
        createI18n({
          legacy: false,
          locale: 'en',
          missingWarn: false,
          fallbackWarn: false,
          messages: { en: { pages: { household: { imIn: { unnamedHousehold: 'Joined {handle}' } } } } },
        }),
      ],
    },
  });
  disposers.push(() => {
    wrapper.unmount();
    client.clear();
  });
  const button = (label: string) => {
    const matches = wrapper.findAll('button').filter((el) => el.text() === label);
    expect(matches).toHaveLength(1);
    return matches[0]!;
  };
  const row = (text: string) => {
    const matches = wrapper.findAll('li').filter((el) => el.text().includes(text));
    expect(matches).toHaveLength(1);
    return matches[0]!;
  };
  const rowAction = (text: string, label: string) => {
    const result = row(text)
      .findAll('button')
      .find((el) => el.text() === label);
    expect(result).toBeDefined();
    return result!;
  };
  const formField = (kind: 'input' | 'select', name: string) =>
    wrapper.get(`${kind}[aria-label="pages.household.invite.${name}"]`);
  await vi.waitFor(() => expect(wrapper.text()).toContain('@reader-fixture'));
  return { userStore, wrapper, button, row, rowAction, formField, client };
}

describe('Household directory read scope and command boundary', () => {
  it('renders the independent household subsets and exact copy intent, with no implicit writes', async () => {
    const s = await fixture();
    expect(listShareMembers).toHaveBeenCalledExactlyOnceWith({
      resourceType: RESOURCE_TYPES.household,
      resourceId: ownHouseholdId,
    });
    expect(listSharedWithMe).toHaveBeenCalledTimes(1);
    expect(listSentShareInvitations).toHaveBeenCalledTimes(1);
    expect(s.wrapper.text()).toContain('@owner-fixture');
    expect(s.wrapper.findAll('li p:first-child').map((item) => item.text())).toEqual([
      '@writer-fixture',
      '@reader-fixture',
      manual.inviteeEmail,
      email.inviteeEmail,
      'Joined joined-owner',
    ]);
    expect(s.row(manual.inviteeEmail).text()).toContain('common.sharing.emailNotSent');
    expect(s.row(manual.inviteeEmail).text()).not.toContain('pages.household.pending.resend');
    expect(s.row(email.inviteeEmail).text()).toContain('pages.household.pending.resend');
    await s.rowAction(manual.inviteeEmail, 'common.actions.copyInviteLink').trigger('click');
    expect(mocks.copy).toHaveBeenCalledExactlyOnceWith({ token: manual.token, resourceType: RESOURCE_TYPES.household });
    expect(createShareInvitation).not.toHaveBeenCalled();
    expect(updateShareMember).not.toHaveBeenCalled();
    expect(revokeShareMember).not.toHaveBeenCalled();
    expect(cancelShareInvitation).not.toHaveBeenCalled();
    expect(leaveShare).not.toHaveBeenCalled();
  });

  it('keeps invite permission, policy, delivery status and explicit recipient updates scoped', async () => {
    const s = await fixture();
    const permission = () => s.formField('select', 'permissionLabel');
    expect(
      permission()
        .findAll('option')
        .map((o) => o.attributes('value')),
    ).toEqual(['read', 'write']);
    expect(permission().element).toHaveProperty('value', 'write');
    await permission().setValue('read');
    expect(s.wrapper.find('select[aria-label="pages.household.invite.writeScopeLabel"]').exists()).toBe(false);
    await s.formField('input', 'emailLabel').setValue('read@example.invalid');
    vi.mocked(createShareInvitation).mockResolvedValueOnce({ ...email, emailOutcome: 'sent' });
    await s.wrapper.get('form').trigger('submit');
    await vi.waitFor(() => expect(mocks.complete).toHaveBeenCalledExactlyOnceWith('invite-household-member'));
    expect(createShareInvitation).toHaveBeenCalledExactlyOnceWith({
      inviteeEmail: 'read@example.invalid',
      resourceType: RESOURCE_TYPES.household,
      resourceId: ownHouseholdId,
      permission: SHARE_PERMISSIONS.read,
      policy: null,
    });
    expect(s.formField('input', 'emailLabel').element).toHaveProperty('value', '');

    await permission().setValue('write');
    await s.formField('select', 'writeScopeLabel').setValue('own');
    await s.formField('input', 'emailLabel').setValue('writer@example.invalid');
    vi.mocked(createShareInvitation).mockResolvedValueOnce({ ...manual, emailOutcome: 'failed' });
    await s.wrapper.get('form').trigger('submit');
    await vi.waitFor(() =>
      expect(mocks.error).toHaveBeenCalledExactlyOnceWith('pages.household.invite.emailDeliveryFailed'),
    );
    expect(vi.mocked(createShareInvitation).mock.calls[1]?.[0]).toEqual({
      inviteeEmail: 'writer@example.invalid',
      resourceType: RESOURCE_TYPES.household,
      resourceId: ownHouseholdId,
      permission: SHARE_PERMISSIONS.write,
      policy: { transactionsWriteScope: TRANSACTIONS_WRITE_SCOPES.own },
    });

    await s.rowAction('@reader-fixture', 'pages.household.permissionChange.setWrite').trigger('click');
    await vi.waitFor(() =>
      expect(updateShareMember).toHaveBeenCalledExactlyOnceWith({
        resourceType: RESOURCE_TYPES.household,
        resourceId: ownHouseholdId,
        userId: memberReader.id,
        permission: SHARE_PERMISSIONS.write,
      }),
    );
    s.userStore.isDemo = true;
    await nextTick();
    expect(s.rowAction('@writer-fixture', 'pages.household.permissionChange.setRead').element).toHaveProperty(
      'disabled',
      true,
    );
  });

  it('preserves explicit confirmation and exact revoke, invitation cancel and joined leave identities', async () => {
    const s = await fixture();
    vi.mocked(revokeShareMember).mockResolvedValueOnce(undefined);
    vi.mocked(cancelShareInvitation).mockResolvedValueOnce(manual);
    vi.mocked(leaveShare).mockResolvedValueOnce(undefined);

    await s.rowAction('@writer-fixture', 'pages.household.revoke.action').trigger('click');
    expect(revokeShareMember).not.toHaveBeenCalled();
    await s.button('pages.household.revoke.confirm').trigger('click');
    await vi.waitFor(() => expect(s.wrapper.find('[role="alertdialog"]').exists()).toBe(false));
    expect(revokeShareMember).toHaveBeenCalledExactlyOnceWith({
      resourceType: RESOURCE_TYPES.household,
      resourceId: ownHouseholdId,
      userId: memberWriter.id,
    });

    await s.rowAction(manual.inviteeEmail, 'pages.household.pending.cancel').trigger('click');
    expect(cancelShareInvitation).not.toHaveBeenCalled();
    await s.button('pages.household.pending.cancelConfirm').trigger('click');
    await vi.waitFor(() => expect(s.wrapper.find('[role="alertdialog"]').exists()).toBe(false));
    expect(cancelShareInvitation).toHaveBeenCalledExactlyOnceWith(manual.id);

    await s.rowAction('Joined joined-owner', 'pages.household.leave.action').trigger('click');
    expect(leaveShare).not.toHaveBeenCalled();
    await s.button('pages.household.leave.confirm').trigger('click');
    await vi.waitFor(() => expect(s.wrapper.find('[role="alertdialog"]').exists()).toBe(false));
    expect(leaveShare).toHaveBeenCalledExactlyOnceWith({
      resourceType: RESOURCE_TYPES.household,
      resourceId: otherHouseholdId,
    });
  });

  it('keeps the pending invitation controls keyed, plain-text, and guarded without moving action scope', async () => {
    const s = await fixture();
    const target = s.row(email.inviteeEmail);
    const send = s.rowAction(email.inviteeEmail, 'pages.household.pending.resend');
    const sendButton = send.element;
    if (!(sendButton instanceof HTMLButtonElement)) throw new Error('Expected a native resend button');
    expect(target.find('p')?.text()).toBe(email.inviteeEmail);
    expect(target.text()).toContain('pages.household.permissions.read');
    expect(target.text()).toContain('pages.household.pending.badge');
    expect(target.text()).not.toContain('common.sharing.emailNotSent');
    expect(target.element.classList.contains('@sm/household:flex-row')).toBe(true);
    sendButton.focus();
    expect(document.activeElement).toBe(sendButton);

    s.client.setQueryData<InvitationListItem[]>(VUE_QUERY_CACHE_KEYS.shareInvitationsSent, [
      ...sent.filter((item) => item.id !== email.id),
      { ...email, permission: SHARE_PERMISSIONS.write },
    ]);
    await vi.waitFor(() => expect(s.row(email.inviteeEmail).text()).toContain('pages.household.permissions.write'));
    expect(s.rowAction(email.inviteeEmail, 'pages.household.pending.resend').element).toBe(sendButton);
    expect(document.activeElement).toBe(sendButton);
    expect(resendShareInvitation).not.toHaveBeenCalled();

    const pending = Promise.withResolvers<Awaited<ReturnType<typeof resendShareInvitation>>>();
    vi.mocked(resendShareInvitation).mockReturnValueOnce(pending.promise);
    await send.trigger('click');
    await vi.waitFor(() => expect(sendButton.disabled).toBe(true));
    await send.trigger('click');
    expect(resendShareInvitation).toHaveBeenCalledExactlyOnceWith(email.id);
    expect(cancelShareInvitation).not.toHaveBeenCalled();
    expect(mocks.copy).not.toHaveBeenCalled();
    pending.resolve({ ...email, emailOutcome: 'failed' });
    await vi.waitFor(() =>
      expect(mocks.error).toHaveBeenCalledExactlyOnceWith('pages.household.pending.resendDeliveryFailed'),
    );
    await vi.waitFor(() => expect(sendButton.disabled).toBe(false));

    s.userStore.isDemo = true;
    await nextTick();
    expect(sendButton.disabled).toBe(true);
    const cancel = s.rowAction(email.inviteeEmail, 'pages.household.pending.cancel');
    expect(cancel.element).toHaveProperty('disabled', true);
    await cancel.trigger('click');
    await send.trigger('click');
    expect(s.wrapper.find('[role="alertdialog"]').exists()).toBe(false);
    expect(cancelShareInvitation).not.toHaveBeenCalled();
    expect(resendShareInvitation).toHaveBeenCalledTimes(1);
    expect(mocks.copy).not.toHaveBeenCalled();
    expect(createShareInvitation).not.toHaveBeenCalled();
    expect(updateShareMember).not.toHaveBeenCalled();
    expect(revokeShareMember).not.toHaveBeenCalled();
    expect(leaveShare).not.toHaveBeenCalled();
  });
});

it('keeps the native invite form and field focused through pending failure and the existing retry', async () => {
  const s = await fixture();
  const form = s.wrapper.get<HTMLFormElement>('form');
  const input = s.wrapper.get<HTMLInputElement>('input[type="email"]');
  const submit = s.button('pages.household.invite.submit').element;
  if (!(submit instanceof HTMLButtonElement)) throw new Error('Expected the native invite submit button');
  expect(form.element.contains(input.element)).toBe(true);
  expect(submit.type).toBe('submit');
  expect(submit.form).toBe(form.element);
  expect(submit.disabled).toBe(true);
  expect(input.attributes('aria-label')).toBe('pages.household.invite.emailLabel');
  expect(s.formField('select', 'permissionLabel').element).toHaveProperty('value', 'write');
  expect(s.formField('select', 'writeScopeLabel').element).toHaveProperty('value', 'all');

  input.element.focus();
  await input.setValue('retry-fixture@example.invalid');
  expect(submit.disabled).toBe(false);
  const pending = Promise.withResolvers<Awaited<ReturnType<typeof createShareInvitation>>>();
  vi.mocked(createShareInvitation).mockReturnValueOnce(pending.promise);
  form.element.requestSubmit(submit);
  await vi.waitFor(() => expect(submit.disabled).toBe(true));
  submit.click();
  expect(createShareInvitation).toHaveBeenCalledExactlyOnceWith({
    inviteeEmail: 'retry-fixture@example.invalid',
    resourceType: RESOURCE_TYPES.household,
    resourceId: ownHouseholdId,
    permission: SHARE_PERMISSIONS.write,
    policy: { transactionsWriteScope: TRANSACTIONS_WRITE_SCOPES.all },
  });
  expect(mocks.complete).not.toHaveBeenCalled();
  pending.reject(new Error('Synthetic invite failure'));
  await vi.waitFor(() => expect(mocks.error).toHaveBeenCalledTimes(1));
  await vi.waitFor(() => expect(submit.disabled).toBe(false));
  expect(input.element.value).toBe('retry-fixture@example.invalid');
  expect(document.activeElement).toBe(input.element);
  expect(s.wrapper.get('form').element).toBe(form.element);

  s.userStore.isDemo = true;
  await nextTick();
  expect(submit.disabled).toBe(true);
  submit.click();
  expect(createShareInvitation).toHaveBeenCalledTimes(1);
  s.userStore.isDemo = false;
  await nextTick();
  expect(submit.disabled).toBe(false);

  vi.mocked(createShareInvitation).mockResolvedValueOnce({ ...email, emailOutcome: 'sent' });
  form.element.requestSubmit(submit);
  await vi.waitFor(() => expect(mocks.complete).toHaveBeenCalledExactlyOnceWith('invite-household-member'));
  expect(createShareInvitation).toHaveBeenCalledTimes(2);
  expect(input.element.value).toBe('');
  expect(document.activeElement).toBe(input.element);
  expect(submit.disabled).toBe(true);
});

it('retains cancellation identity through a failed response and invalidates only the sent-invitation list on retry', async () => {
  const s = await fixture();
  const invalidate = vi.spyOn(s.client, 'invalidateQueries');
  const mutate = vi.mocked(cancelShareInvitation);
  const pending = Promise.withResolvers<Awaited<ReturnType<typeof cancelShareInvitation>>>();
  mutate
    .mockReturnValueOnce(pending.promise)
    .mockResolvedValueOnce({ ...email, status: SHARE_INVITATION_STATUSES.revoked });

  await s.rowAction(email.inviteeEmail, 'pages.household.pending.cancel').trigger('click');
  expect(mutate).not.toHaveBeenCalled();
  const alert = s.wrapper.get('[role="alertdialog"]').element;
  const confirm = () => s.button('pages.household.pending.cancelConfirm');
  expect(alert.textContent).toContain('pages.household.pending.cancelDescription');
  await confirm().trigger('click');
  await vi.waitFor(() => expect(confirm().element).toHaveProperty('disabled', true));
  await confirm().trigger('click');
  expect(mutate).toHaveBeenCalledExactlyOnceWith(email.id);
  expect(invalidate).not.toHaveBeenCalled();

  pending.reject(new Error('Synthetic cancellation failure'));
  await vi.waitFor(() => expect(mocks.error).toHaveBeenCalledOnce());
  await vi.waitFor(() => expect(confirm().element).toHaveProperty('disabled', false));
  expect(s.wrapper.get('[role="alertdialog"]').element).toBe(alert);
  expect(invalidate).not.toHaveBeenCalled();

  vi.mocked(listSentShareInvitations).mockResolvedValueOnce(sent.filter((item) => item.id !== email.id));
  await confirm().trigger('click');
  await vi.waitFor(() => expect(s.wrapper.find('[role="alertdialog"]').exists()).toBe(false));
  await vi.waitFor(() => expect(s.wrapper.text()).not.toContain(email.inviteeEmail));
  expect(mutate.mock.calls).toEqual([[email.id], [email.id]]);
  expect(invalidate).toHaveBeenCalledExactlyOnceWith({ queryKey: VUE_QUERY_CACHE_KEYS.shareInvitationsSent });
  expect(mocks.notify).toHaveBeenCalledExactlyOnceWith('pages.household.pending.cancelSuccess');
  expect(s.wrapper.text()).toContain(manual.inviteeEmail);
  expect(onMutationsOtherThanCancel()).toBe(false);
});

function onMutationsOtherThanCancel() {
  return [createShareInvitation, resendShareInvitation, revokeShareMember, updateShareMember, leaveShare].some(
    (command) => vi.mocked(command).mock.calls.length,
  );
}
