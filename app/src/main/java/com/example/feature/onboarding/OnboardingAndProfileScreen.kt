package com.example.feature.onboarding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.MoallemViewModel
import com.example.R
import com.example.database.TeacherProfileEntity
import com.example.designsystem.*
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.LocalMoallemColors

@Composable
fun OnboardingScreen(
    viewModel: MoallemViewModel,
    onComplete: () -> Unit,
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val curricula by viewModel.curricula.collectAsStateWithLifecycle()
    val ext = LocalMoallemColors.current
    val context = LocalContext.current

    var fullName by remember { mutableStateOf("") }
    var jobTitle by remember { mutableStateOf("معلم / مدرس") }
    var country by remember { mutableStateOf("سوريا") }
    var city by remember { mutableStateOf("دمشق") }
    var institution by remember { mutableStateOf("") }
    var selectedCurriculum by remember { mutableStateOf("المنهاج السوري الرسمي") }
    var specialties by remember { mutableStateOf("الرياضيات") }
    var stages by remember { mutableStateOf("المرحلة الإعدادية، المرحلة الثانوية") }
    var showSignature by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_editorial_desk_banner),
                contentDescription = tr("خلفية مُعلِّم PRO", "Moallem PRO Hero"),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(DeepNavy.copy(alpha = 0.55f), DeepNavy.copy(alpha = 0.92f))
                        )
                    ),
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusBadge(
                        text = "MOALLEM AI",
                        containerColor = ext.gold.copy(alpha = 0.22f),
                        contentColor = Color(0xFFF9E4B0),
                    )
                    TextButton(
                        onClick = { viewModel.setArabic(!prefs.isArabic) },
                        modifier = Modifier.testTag("onboarding_lang_toggle"),
                    ) {
                        Icon(Icons.Outlined.Language, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (prefs.isArabic) "English" else "العربية", color = Color.White)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = tr("مُعلِّم PRO", "Moallem PRO"),
                        style = MaterialTheme.typography.displayMedium,
                        color = Color.White,
                    )
                    Text(
                        text = tr("«كل أدوات المعلم في مكان واحد»", "Every teaching tool in one place"),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFFF3D899),
                    )
                    Text(
                        text = tr(
                            "إعداد سريع لملفك التعليمي — المنهاج السوري مجهز مسبقاً ويمكنك إضافة أي منهاج آخر",
                            "Quick teacher profile setup — Syrian curriculum pre-loaded, customize anytime"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionHeader(title = tr("بيانات المدرس الأساسية", "Teacher Profile Basics"))

            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = { Text(tr("الاسم الكامل للمدرس *", "Full Name *")) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_name_input"),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = jobTitle,
                    onValueChange = { jobTitle = it },
                    label = { Text(tr("المسمى الوظيفي", "Job Title")) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = institution,
                    onValueChange = { institution = it },
                    label = { Text(tr("المدرسة / الجامعة", "School / University")) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = country,
                    onValueChange = { country = it },
                    label = { Text(tr("الدولة", "Country")) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = { Text(tr("المدينة", "City")) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            SectionHeader(title = tr("المنهاج والتخصص", "Curriculum & Specialty"))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                curricula.forEach { item ->
                    val selected = selectedCurriculum == item.name
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedCurriculum = item.name },
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) ext.gold else ext.cardBorder,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Outlined.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(item.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(item.country, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (selected) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = ext.success)
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = specialties,
                onValueChange = { specialties = it },
                label = { Text(tr("التخصصات والمواد (مفصولة بفاصلة)", "Subjects / Specialties")) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = stages,
                onValueChange = { stages = it },
                label = { Text(tr("المراحل الدراسية", "Academic Stages")) },
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedButton(
                onClick = { showSignature = !showSignature },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Outlined.Draw, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("إضافة توقيع المدرس على المستندات (اختياري)", "Add Teacher Signature (Optional)"))
            }

            if (showSignature) {
                SignaturePadCard(
                    onSaveSignature = { bmp ->
                        viewModel.saveSignatureBitmap(context.filesDir, bmp)
                    }
                )
            }

            Spacer(Modifier.height(6.dp))

            val fallbackTeacherName = tr("الأستاذ / المعلمة", "Teacher")
            Button(
                onClick = {
                    val finalName = fullName.trim().ifBlank { fallbackTeacherName }
                    viewModel.saveProfile(
                        TeacherProfileEntity(
                            fullName = finalName,
                            jobTitle = jobTitle.trim(),
                            country = country.trim(),
                            city = city.trim(),
                            institution = institution.trim(),
                            defaultCurriculum = selectedCurriculum,
                            specialtiesCsv = specialties.trim(),
                            stagesCsv = stages.trim(),
                            languagesCsv = if (prefs.isArabic) "العربية، الإنجليزية" else "English, Arabic",
                            printHeader = institution.trim().ifBlank { selectedCurriculum },
                            printFooter = "أُعدّ بواسطة منصة مُعلِّم PRO",
                            isActive = true,
                        ),
                        markOnboardingDone = true,
                    )
                    onComplete()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("onboarding_start_button"),
            ) {
                Text(tr("حفظ والانتقال إلى لوحة التحكم", "Save & Enter Dashboard"))
            }

            TextButton(
                onClick = {
                    viewModel.setOnboardingCompleted(true)
                    onComplete()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_skip_button"),
            ) {
                Text(tr("تخطي الإعداد الآن وإكماله لاحقاً", "Skip for now"))
            }
        }
    }
}

@Composable
fun TeacherProfileScreen(
    viewModel: MoallemViewModel,
    onBack: () -> Unit,
) {
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val active by viewModel.activeProfile.collectAsStateWithLifecycle()
    val curricula by viewModel.curricula.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ext = LocalMoallemColors.current

    var editingId by remember(active?.id) { mutableStateOf(active?.id ?: 0L) }
    var fullName by remember(active?.id) { mutableStateOf(active?.fullName ?: "") }
    var jobTitle by remember(active?.id) { mutableStateOf(active?.jobTitle ?: "") }
    var country by remember(active?.id) { mutableStateOf(active?.country ?: "سوريا") }
    var city by remember(active?.id) { mutableStateOf(active?.city ?: "") }
    var institution by remember(active?.id) { mutableStateOf(active?.institution ?: "") }
    var curriculum by remember(active?.id) { mutableStateOf(active?.defaultCurriculum ?: "المنهاج السوري الرسمي") }
    var specialties by remember(active?.id) { mutableStateOf(active?.specialtiesCsv ?: "") }
    var stages by remember(active?.id) { mutableStateOf(active?.stagesCsv ?: "") }
    var experience by remember(active?.id) { mutableStateOf((active?.experienceYears ?: 0).toString()) }
    var languages by remember(active?.id) { mutableStateOf(active?.languagesCsv ?: "العربية") }
    var avatarUri by remember(active?.id) { mutableStateOf(active?.avatarUri ?: "") }
    var printHeader by remember(active?.id) { mutableStateOf(active?.printHeader ?: "") }
    var printFooter by remember(active?.id) { mutableStateOf(active?.printFooter ?: "") }

    var showNewCurriculumDialog by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            viewModel.compressAndStoreAvatar(uri) { webpPath ->
                avatarUri = webpPath
            }
        }
    }

    Scaffold(
        topBar = {
            MoallemTopBar(
                title = tr("الملف الشخصي والملفات التعليمية", "Teacher Profiles"),
                subtitle = tr("تعدد الملفات • التوقيع • إعدادات الطباعة", "Multi-profile • Signature • Print"),
                onBack = onBack,
                actions = {
                    val newJobTitle = tr("ملف تعليمي جديد", "New Teaching Profile")
                    IconButton(
                        onClick = {
                            editingId = 0L
                            fullName = ""
                            jobTitle = newJobTitle
                            institution = ""
                            specialties = ""
                        },
                        modifier = Modifier.testTag("add_new_profile_button"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = tr("ملف جديد", "New Profile"))
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (profiles.isNotEmpty()) {
                SectionHeader(title = tr("الملفات التعليمية المحفوظة (${profiles.size})", "Saved Profiles (${profiles.size})"))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    profiles.forEach { p ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.switchProfile(p.id) },
                            border = BorderStroke(
                                width = if (p.isActive) 1.5.dp else 1.dp,
                                color = if (p.isActive) ext.gold else ext.cardBorder,
                            ),
                            colors = CardDefaults.cardColors(
                                containerColor = if (p.isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(p.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("${p.institution.ifBlank { p.defaultCurriculum }} • ${p.specialtiesCsv}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (p.isActive) {
                                        StatusBadge(tr("نشط", "Active"), ext.successContainer, ext.success)
                                    }
                                    if (profiles.size > 1) {
                                        IconButton(onClick = { viewModel.deleteProfile(p.id) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = tr("حذف", "Delete"), tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Avatar row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (avatarUri.isNotBlank()) {
                        AsyncImage(
                            model = avatarUri,
                            contentDescription = tr("صورة المدرس", "Teacher photo"),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(34.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (editingId == 0L) tr("إنشاء ملف مدرس جديد", "Create New Teacher Profile") else tr("تعديل الملف النشط", "Edit Active Profile"),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    TextButton(
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("اختيار صورة شخصية من المعرض", "Pick profile photo"))
                    }
                }
            }

            OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text(tr("الاسم الكامل *", "Full Name *")) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = jobTitle, onValueChange = { jobTitle = it }, label = { Text(tr("المسمى الوظيفي", "Job Title")) }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = country, onValueChange = { country = it }, label = { Text(tr("الدولة", "Country")) }, modifier = Modifier.weight(1f))
                OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text(tr("المدينة", "City")) }, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = institution, onValueChange = { institution = it }, label = { Text(tr("المدرسة / الجامعة / المركز", "Institution")) }, modifier = Modifier.fillMaxWidth())

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("المنهاج المعتمد: $curriculum", "Curriculum: $curriculum"), style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = { showNewCurriculumDialog = true }) {
                    Text(tr("+ إضافة منهاج دولة", "+ Add Curriculum"))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                curricula.take(3).forEach { c ->
                    FilterChip(
                        selected = curriculum == c.name,
                        onClick = { curriculum = c.name },
                        label = { Text(c.country) },
                    )
                }
            }

            OutlinedTextField(value = specialties, onValueChange = { specialties = it }, label = { Text(tr("التخصصات", "Specialties")) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = stages, onValueChange = { stages = it }, label = { Text(tr("المراحل الدراسية", "Stages")) }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = experience, onValueChange = { experience = it.filter(Char::isDigit) }, label = { Text(tr("سنوات الخبرة", "Years Exp.")) }, modifier = Modifier.weight(1f))
                OutlinedTextField(value = languages, onValueChange = { languages = it }, label = { Text(tr("اللغات", "Languages")) }, modifier = Modifier.weight(1f))
            }

            SectionHeader(title = tr("إعدادات الترويسة والطباعة والتوقيع", "Print Header, Footer & Signature"))
            OutlinedTextField(value = printHeader, onValueChange = { printHeader = it }, label = { Text(tr("ترويسة المستندات والامتحانات", "Document Header")) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = printFooter, onValueChange = { printFooter = it }, label = { Text(tr("تذييل المستندات", "Document Footer")) }, modifier = Modifier.fillMaxWidth())

            SignaturePadCard(onSaveSignature = { bmp -> viewModel.saveSignatureBitmap(context.filesDir, bmp) })

            Button(
                onClick = {
                    if (fullName.isBlank()) {
                        viewModel.showToast("يرجى إدخال اسم المدرس")
                        return@Button
                    }
                    viewModel.saveProfile(
                        TeacherProfileEntity(
                            id = editingId,
                            fullName = fullName.trim(),
                            jobTitle = jobTitle.trim(),
                            country = country.trim(),
                            city = city.trim(),
                            institution = institution.trim(),
                            defaultCurriculum = curriculum,
                            specialtiesCsv = specialties.trim(),
                            stagesCsv = stages.trim(),
                            experienceYears = experience.toIntOrNull() ?: 0,
                            languagesCsv = languages.trim(),
                            avatarUri = avatarUri,
                            signaturePath = active?.signaturePath.orEmpty(),
                            printHeader = printHeader.trim(),
                            printFooter = printFooter.trim(),
                            isActive = true,
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_profile_button"),
            ) {
                Text(tr("حفظ الملف الشخصي", "Save Profile"))
            }
        }
    }

    if (showNewCurriculumDialog) {
        var cCountry by remember { mutableStateOf("") }
        var cName by remember { mutableStateOf("") }
        var cStages by remember { mutableStateOf("الابتدائية، المتوسطة، الثانوية") }
        var cSubjects by remember { mutableStateOf("الرياضيات، العلوم، اللغة العربية، الإنجليزية") }
        AlertDialog(
            onDismissRequest = { showNewCurriculumDialog = false },
            title = { Text(tr("إضافة منهاج جديد", "Add Custom Curriculum")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = cCountry, onValueChange = { cCountry = it }, label = { Text(tr("الدولة / الجهة", "Country / Institution")) })
                    OutlinedTextField(value = cName, onValueChange = { cName = it }, label = { Text(tr("اسم المنهاج", "Curriculum Name")) })
                    OutlinedTextField(value = cStages, onValueChange = { cStages = it }, label = { Text(tr("المراحل", "Stages")) })
                    OutlinedTextField(value = cSubjects, onValueChange = { cSubjects = it }, label = { Text(tr("المواد", "Subjects")) })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (cName.isNotBlank()) {
                        viewModel.addCustomCurriculum(cCountry, cName, cStages, cSubjects)
                        curriculum = cName.trim()
                        showNewCurriculumDialog = false
                    }
                }) { Text(tr("إضافة", "Add")) }
            },
            dismissButton = {
                TextButton(onClick = { showNewCurriculumDialog = false }) { Text(tr("إلغاء", "Cancel")) }
            },
        )
    }
}
