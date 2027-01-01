package com.vaaikanakku.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaaikanakku.app.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun whenText(at: Long): String = SimpleDateFormat("dd/MM/yyyy h:mm a", Locale.ENGLISH).format(Date(at))
private fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date())
const val PASSWORD_MIN = 8

/** Keeping a copy of the book outside this phone, and bringing it back. */
@Composable
fun SafePage(d: Desk) {
    val w = LocalWords.current
    var one by remember { mutableStateOf("") }
    var two by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val file = rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { if (it != null) d.backUp(it, one) }
    val restore = pickBackup(d)
    Column(Modifier.fillMaxSize()) {
        PageTop(w.safe, { d.back() }, if (d.backedUpAt == 0L) w.neverBacked else w.lastBacked(whenText(d.backedUpAt)))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(14.dp)) {
            Text(w.safeWhy, size = 18.sp)
            Field(one, { one = it.take(40); error = null }, w.newPassword, keyboard = KeyboardType.Password)
            Field(two, { two = it.take(40); error = null }, w.passwordAgain, keyboard = KeyboardType.Password)
            Text(w.passwordWarn, size = 17.sp, weight = FontWeight.SemiBold)
            Note(error)
            BigButton(if (d.busy) w.working else w.backUp, {
                error = when { one.length < PASSWORD_MIN -> w.shortPassword; one != two -> w.notSame; else -> null }
                if (error == null) file.launch("kanakku-${today()}.knote")
            }, Modifier.fillMaxWidth(), enabled = !d.busy)

            Text(w.restoreTitle, Modifier.padding(top = 18.dp), 21.sp, weight = FontWeight.Bold)
            Text(w.restoreWhy, size = 18.sp)
            LineButton(w.restore, restore, Modifier.fillMaxWidth())

            Text(w.excel, Modifier.padding(top = 18.dp), 21.sp, weight = FontWeight.Bold)
            Text(w.excelWhy, size = 18.sp)
            for (t in Table.entries) {
                val save = rememberLauncherForActivityResult(CreateDocument("text/csv")) { if (it != null) d.export(t, it) }
                LineButton(w.table(t), { save.launch("${t.name.lowercase()}-${today()}.csv") }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
fun pickBackup(d: Desk): () -> Unit {
    val pick = rememberLauncherForActivityResult(OpenDocument()) { if (it != null) d.sheet = Sheet.Restore(it) }
    return { pick.launch(arrayOf("*/*")) } // file apps do not know our file type
}

@Composable
fun RestoreSheet(d: Desk, s: Sheet.Restore) = Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) {
    val w = LocalWords.current
    var password by remember { mutableStateOf("") }
    val found = d.opened
    DisposableEffect(Unit) { onDispose { d.closeBackup() } }
    Text(w.restoreTitle, size = 22.sp, weight = FontWeight.Bold)
    if (found == null) {
        Field(password, { password = it.take(40); d.backupError = null }, w.password, keyboard = KeyboardType.Password, focus = true, onDone = { d.openBackup(s.file, password) })
        Note(d.backupError)
        BigButton(if (d.busy) w.working else w.openIt, { d.openBackup(s.file, password) }, Modifier.fillMaxWidth(), enabled = password.isNotEmpty() && !d.busy)
    } else {
        Text(found.shop, size = 21.sp, weight = FontWeight.Bold)
        Text(whenText(found.at), size = 18.sp)
        Text(w.inside(found.bills, found.items, found.customers), size = 18.sp)
        if (d.billsHere > 0) Note(w.willReplace(d.billsHere))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LineButton(w.keep, { d.sheet = null }, Modifier.weight(1f).heightIn(min = 60.dp))
            BigButton(w.restoreYes, { d.acceptBackup() }, Modifier.weight(1f))
        }
    }
}
