package cn.qingdu.prompt

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

internal object Languages {
    private const val KEY="ui_language"
    private fun prefs(context:Context)=context.getSharedPreferences("qingdu",Context.MODE_PRIVATE)

    // Android 13 and later share the choice with the system's app language page.
    fun current(context:Context):String = if(Build.VERSION.SDK_INT>=33) {
        context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags().substringBefore(',')
    } else prefs(context).getString(KEY,"").orEmpty()

    fun wrap(base:Context):Context {
        if(Build.VERSION.SDK_INT>=33) return base
        val tag=current(base)
        if(tag.isEmpty()) return base
        val config=Configuration(base.resources.configuration)
        config.setLocales(LocaleList.forLanguageTags(tag))
        return base.createConfigurationContext(config)
    }

    fun select(activity:MainActivity,tag:String) {
        if(tag==current(activity)) return
        if(Build.VERSION.SDK_INT>=33) {
            activity.getSystemService(LocaleManager::class.java).applicationLocales=LocaleList.forLanguageTags(tag)
        } else {
            prefs(activity).edit().putString(KEY,tag).apply()
            activity.recreate()
        }
    }
}

@Composable
internal fun LanguageSetting(app:MainActivity) {
    var show by remember { mutableStateOf(false) }
    var selectedTag by remember { mutableStateOf(Languages.current(app)) }
    val choices=linkedMapOf(
        "" to app.getString(R.string.system_language),
        "zh-Hans" to "简体中文",
        "en" to "English",
        "es" to "Español",
        "fr" to "Français",
        "de" to "Deutsch",
        "pt" to "Português",
        "ja" to "日本語"
    )
    Row(Modifier.fillMaxWidth().clickable { show=true }.heightIn(min=52.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Symbol(Mark.Globe,Teal,21)
        Spacer(Modifier.width(10.dp))
        OneLine(app.getString(R.string.language),Modifier.weight(1f))
        OneLine(choices[selectedTag]?:choices.getValue(""),size=14,color=Teal)
        Icon(Icons.Default.KeyboardArrowDown,null,tint=Teal)
    }
    if(show) AlertDialog(
        onDismissRequest={show=false},
        title={Text(app.getString(R.string.language_title))},
        text={
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                choices.forEach { (tag,label) ->
                    val active=tag==selectedTag
                    Row(Modifier.fillMaxWidth().selectable(active,role=Role.RadioButton) {
                        show=false
                        selectedTag=tag
                        Languages.select(app,tag)
                    }.heightIn(min=50.dp),verticalAlignment=Alignment.CenterVertically) {
                        RadioButton(selected=active,onClick=null)
                        Spacer(Modifier.width(16.dp))
                        OneLine(label,color=if(active) Teal else Ink)
                    }
                }
            }
        },
        confirmButton={TextButton({show=false}) {Text(app.getString(R.string.cancel))}}
    )
}
