import { ArrowRight } from 'lucide-react-native';
import { useState } from 'react';
import { KeyboardAvoidingView, Platform, ScrollView } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { authClient } from './api';
import { Oyen } from './mascot';
import { Senja, Brand, Button, Field, Enter, Notice, T, s, colors } from './ui';

export function Login() {
  const [signup, setSignup] = useState(false);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [name, setName] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  async function login() {
    setBusy(true);
    setError('');
    try {
      const input = { email: email.trim(), password };
      const result = signup
        ? await authClient().signUp.email({ ...input, name: name.trim() })
        : await authClient().signIn.email(input);
      if (result.error) {
        setError(
          signup
            ? 'Pendaftaran gagal. Periksa alamat email dan panjang kata sandi.'
            : 'Email atau kata sandi salah, atau email belum diverifikasi.',
        );
        return;
      }
      if (signup && !result.data?.token) {
        setSignup(false);
        setError('Periksa email untuk verifikasi, lalu masuk.');
      }
    } catch {
      setError('Server Lajur belum terhubung. Periksa koneksi lalu coba lagi.');
    } finally {
      setBusy(false);
    }
  }
  return (
    <SafeAreaView style={s.screen}>
      <KeyboardAvoidingView style={s.grow} behavior={Platform.OS === 'ios' ? 'padding' : undefined}>
        <ScrollView
          keyboardShouldPersistTaps="handled"
          contentContainerStyle={[s.body, { flexGrow: 1, justifyContent: 'center' }]}
        >
          <Enter>
            <Senja>
              <Brand />
              <Oyen roam size={82} />
            </Senja>
            {__DEV__ && (
              <T face="caption" tone={colors.muted}>
                Server uji · Gunakan data contoh saja.
              </T>
            )}

            <T face="title">{signup ? 'Buat akun' : 'Selamat datang'}</T>
            <T tone={colors.muted}>
              {signup ? 'Satu akun untuk seluruh rekeningmu.' : 'Masuk untuk melihat saldo dan jurnalmu.'}
            </T>
          </Enter>
          <Enter i={1}>
            {signup && <Field title="Nama" value={name} onChangeText={setName} autoComplete="name" />}
            <Field
              title="Email"
              value={email}
              keyboardType="email-address"
              autoComplete="email"
              autoCapitalize="none"
              onChangeText={setEmail}
              placeholder="nama@contoh.id"
            />
            <Field
              title="Kata sandi"
              value={password}
              onChangeText={setPassword}
              secureTextEntry
              autoComplete={signup ? 'new-password' : 'current-password'}
              placeholder="Minimal 8 karakter"
            />
            <Notice message={error} />
            <Button
              title={busy ? 'Menghubungkan…' : signup ? 'Daftar' : 'Masuk'}
              icon={ArrowRight}
              disabled={busy || !email.trim() || !password || (signup && !name.trim())}
              onPress={login}
            />
            <Button
              variant="link"
              disabled={busy}
              title={signup ? 'Sudah punya akun? Masuk' : 'Buat akun baru'}
              onPress={() => {
                setSignup(!signup);
                setError('');
              }}
            />
          </Enter>
        </ScrollView>
      </KeyboardAvoidingView>
    </SafeAreaView>
  );
}
