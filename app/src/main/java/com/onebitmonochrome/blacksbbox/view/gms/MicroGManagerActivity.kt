package com.onebitmonochrome.blacksbbox.view.gms

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Switch
import androidx.activity.result.contract.ActivityResultContracts
import androidx.recyclerview.widget.LinearLayoutManager
import cbfg.rvadapter.RVAdapter
import com.afollestad.materialdialogs.MaterialDialog
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.app.AppManager
import com.onebitmonochrome.blacksbbox.bean.GmsBean
import com.onebitmonochrome.blacksbbox.databinding.ActivityGmsBinding
import com.onebitmonochrome.blacksbbox.util.inflate
import com.onebitmonochrome.blacksbbox.util.toast
import com.onebitmonochrome.blacksbbox.view.base.LoadingActivity
import top.niunaijun.blackbox.BlackBoxCore
import kotlin.concurrent.thread

/**
 * microG counterpart of [GmsManagerActivity]: same per-user switch UI,
 * but instead of cloning the phone's real Google services it installs
 * microG APKs the user picks (Services Core, Companion, GSF) as guests.
 * Signature spoofing is already handled by the container, so this works
 * on a de-Googled phone. The user picks per profile: GMS Manager for
 * real Google, microG Manager for microG.
 */
class MicroGManagerActivity : LoadingActivity() {

    private lateinit var mAdapter: RVAdapter<GmsBean>
    private val viewBinding: ActivityGmsBinding by inflate()
    private var pendingUserID: Int = 0
    private var pendingSwitch: Switch? = null

    private val pickApks = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) {
            pendingSwitch?.isChecked = false
            return@registerForActivityResult
        }
        showLoading()
        val userID = pendingUserID
        thread {
            var ok = 0
            var fail = 0
            for (uri in uris) {
                val result = BlackBoxCore.get().installPackageAsUser(uri, userID)
                if (result.success) ok++ else fail++
            }
            runOnUiThread {
                hideLoading()
                refresh()
                toast(getString(R.string.microg_install_result, ok, fail))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(viewBinding.root)
        initToolbar(viewBinding.toolbarLayout.toolbar, R.string.microg_manager, true)
        mAdapter = RVAdapter<GmsBean>(this, GmsAdapter { bean ->
            wipeMicroG(bean.userID)
        }).bind(viewBinding.recyclerView)
            .setItemClickListener { view, item, _ ->
                val checkbox = view.findViewById<Switch>(R.id.checkbox)
                if (item.isInstalledGms) {
                    uninstallMicroG(item.userID, checkbox)
                } else {
                    installMicroG(item.userID, checkbox)
                }
            }
        viewBinding.recyclerView.layoutManager = LinearLayoutManager(this)
        refresh()
    }

    private fun refresh() {
        // Same as GmsViewModel: user/package queries are IPC to the
        // :black server and must not run on the UI thread.
        thread {
            val users = BlackBoxCore.get().users
            val items = if (users.isEmpty()) {
                listOf(GmsBean(0, "User 0",
                    BlackBoxCore.get().isMicroGInstalled(0),
                    BlackBoxCore.get().hasMicroGTraces(0)))
            } else users.map { user ->
            val name = AppManager.mRemarkSharedPreferences
                .getString("Remark${user.id}", "User ${user.id}") ?: ""
            GmsBean(
                user.id, name,
                BlackBoxCore.get().isMicroGInstalled(user.id),
                BlackBoxCore.get().hasMicroGTraces(user.id)
            )
            }
            runOnUiThread { mAdapter.setItems(items) }
        }
    }

    private fun installMicroG(userID: Int, checkbox: Switch) {
        MaterialDialog(this).show {
            title(R.string.microg_enable)
            message(R.string.microg_enable_hint)
            positiveButton(R.string.done) {
                downloadAndInstallMicroG(userID, checkbox)
            }
            neutralButton(R.string.microg_pick_apks) {
                pendingUserID = userID
                pendingSwitch = checkbox
                pickApks.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
            }
            negativeButton(R.string.cancel) {
                checkbox.isChecked = !checkbox.isChecked
            }
        }
    }

    private fun uninstallMicroG(userID: Int, checkbox: Switch) {
        MaterialDialog(this).show {
            title(R.string.microg_disable)
            message(R.string.microg_disable_hint)
            positiveButton(R.string.done) {
                showLoading()
                thread {
                    val ok = BlackBoxCore.get().uninstallMicroG(userID)
                    runOnUiThread {
                        hideLoading()
                        refresh()
                        toast(if (ok) R.string.uninstall_success else R.string.uninstall_fail)
                    }
                }
            }
            negativeButton(R.string.cancel) {
                checkbox.isChecked = !checkbox.isChecked
            }
        }
    }

    private fun wipeMicroG(userID: Int) {
        MaterialDialog(this).show {
            title(R.string.microg_wipe)
            message(R.string.microg_wipe_hint)
            positiveButton(R.string.done) {
                showLoading()
                thread {
                    val ok = BlackBoxCore.get().uninstallMicroG(userID)
                    runOnUiThread {
                        hideLoading()
                        refresh()
                        toast(if (ok) R.string.uninstall_success else R.string.uninstall_fail)
                    }
                }
            }
            negativeButton(R.string.cancel)
        }
    }

    /**
     * Full switch behaviour, like GMS Manager: flipping it on downloads
     * the current official microG components from microg.org's F-Droid
     * repo and installs them as guests in this profile. No APK picking
     * needed; the picker stays as an offline fallback.
     */
    private fun downloadAndInstallMicroG(userID: Int, checkbox: Switch) {
        showLoading()
        thread {
            var ok = 0
            var fail = 0
            try {
                val indexUrl = "https://microg.org/fdroid/repo/index-v1.json"
                val index = org.json.JSONObject(
                    java.net.URL(indexUrl).openStream().bufferedReader().readText()
                ).getJSONObject("packages")
                val wanted = listOf(
                    "com.google.android.gms",
                    "com.android.vending",
                    "com.google.android.gsf"
                )
                for (pkg in wanted) {
                    try {
                        val apkName = index.getJSONArray(pkg)
                            .getJSONObject(0).getString("apkName")
                        val file = java.io.File(cacheDir, apkName)
                        java.net.URL("https://microg.org/fdroid/repo/$apkName")
                            .openStream().use { input ->
                                file.outputStream().use { input.copyTo(it) }
                            }
                        val result = BlackBoxCore.get()
                            .installPackageAsUser(file, userID)
                        if (result.success) ok++ else fail++
                        file.delete()
                    } catch (t: Throwable) {
                        fail++
                    }
                }
            } catch (t: Throwable) {
                fail++
            }
            runOnUiThread {
                hideLoading()
                refresh()
                if (ok == 0) checkbox.isChecked = false
                toast(getString(R.string.microg_install_result, ok, fail))
            }
        }
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, MicroGManagerActivity::class.java))
        }
    }
}
