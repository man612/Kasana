// The Windows test slot opens id.lajur.lab.MainActivity directly. Only change
// the generated Android identifiers when building for this reserved test slot.
module.exports = ({ config }) => {
  if (process.env.LAJUR_PREVIEW_SLOT === '1') {
    config.android.package = 'id.lajur.lab.preview';
    config.android.versionCode = 2;
  }
  return config;
};
