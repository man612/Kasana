// Gradle 9 disallows a trailing period in a project identifier. Keep the display name intact.
const { withSettingsGradle, withMainActivity, withAndroidManifest } = require('expo/config-plugins');
const withName = (config) =>
  withSettingsGradle(config, (mod) => {
    mod.modResults.contents = mod.modResults.contents.replace(
      /^rootProject.name = .*$/m,
      "rootProject.name = 'LajurMobile'",
    );
    return mod;
  });

module.exports = (config) => {
  config = withName(config);
  if (config.android?.package !== 'id.lajur.lab.preview') return config;
  config = withMainActivity(config, (mod) => {
    const main = mod.modResults;
    const prefix = 'package id.lajur.lab.preview';
    if (main.contents.startsWith('package id.lajur.lab\n')) return mod;
    if (!main.contents.includes(prefix)) throw new Error('Unexpected preview namespace');
    main.contents = main.contents.replace(
      prefix,
      'package id.lajur.lab\n\nimport id.lajur.lab.preview.BuildConfig\nimport id.lajur.lab.preview.R',
    );
    return mod;
  });
  return withAndroidManifest(config, (mod) => {
    const app = mod.modResults.manifest.application[0];
    app.$['android:usesCleartextTraffic'] = 'false';
    const main = app.activity.find((a) => ['.MainActivity', 'id.lajur.lab.MainActivity'].includes(a.$['android:name']));
    if (!main) throw new Error('Expo launcher missing');
    main.$['android:name'] = 'id.lajur.lab.MainActivity';
    // The offline slot has no authentication callback or external routes.
    main['intent-filter'] = main['intent-filter'].filter((filter) =>
      filter.action?.some((action) => action.$['android:name'] === 'android.intent.action.MAIN'),
    );
    return mod;
  });
};
