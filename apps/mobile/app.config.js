// The Windows test slot opens id.lajur.lab.MainActivity directly. Only change
// the generated Android identifiers when building for this reserved test slot.
module.exports = ({ config }) => {
  if (process.env.LAJUR_PREVIEW_SLOT === '1') {
    config.android.package = 'id.lajur.lab.preview';
    config.android.versionCode = 3;
    config.plugins = config.plugins.map((plugin) =>
      plugin === 'expo-dev-client' ? [plugin, { addGeneratedScheme: false }] : plugin,
    );
    config.android.allowBackup = false;
    config.android.blockedPermissions = [
      'SYSTEM_ALERT_WINDOW',
      'INTERNET',
      'ACCESS_WIFI_STATE',
      'ACCESS_NETWORK_STATE',
      'ACCESS_LOCAL_NETWORK',
      'CHANGE_WIFI_MULTICAST_STATE',
      'VIBRATE',
      'USE_BIOMETRIC',
      'USE_FINGERPRINT',
      'READ_EXTERNAL_STORAGE',
      'WRITE_EXTERNAL_STORAGE',
    ].map((name) => 'android.permission.' + name);
  }
  return config;
};
