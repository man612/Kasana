package id.lajur.lab

import android.app.Application

internal class StagingApplication : Application(), SyntheticSessionFactory {
    override fun open(): SessionChannel {
        check(BuildConfig.BUILD_TYPE == "staging" && packageName == "id.lajur.lab.staging")
        return HttpBookChannel(BookOrigin.staging(BuildConfig.STAGING_ORIGIN))
    }
}
