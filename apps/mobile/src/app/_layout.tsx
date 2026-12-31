import '../global.css';

import { useFonts } from 'expo-font';
import { Stack } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { GestureHandlerRootView } from 'react-native-gesture-handler';

import { CompanionProvider } from '../mascot';
import { colors } from '../ui';
export default function Layout() {
  const [ready, error] = useFonts({
    JakartaRegular: require('../../assets/fonts/garage_jakarta400.ttf'),
    JakartaDemi: require('../../assets/fonts/garage_jakarta600.ttf'),
    Jakarta: require('../../assets/fonts/garage_jakarta500.ttf'),
    JakartaSemi: require('../../assets/fonts/garage_jakarta650.ttf'),
    JakartaBold: require('../../assets/fonts/garage_jakarta730.ttf'),
  });
  if (!ready && !error) return null;
  return (
    <GestureHandlerRootView style={{ flex: 1 }}>
      <StatusBar style="light" />
      <CompanionProvider>
        <Stack screenOptions={{ headerShown: false, contentStyle: { backgroundColor: colors.bg } }} />
      </CompanionProvider>
    </GestureHandlerRootView>
  );
}
