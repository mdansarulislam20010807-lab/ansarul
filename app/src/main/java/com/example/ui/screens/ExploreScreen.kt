package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.NovaDestination
import com.example.data.strings.NovaStrings

private data class ExploreFeatureCard(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val promptToSend: String? = null,
    val targetScreen: NovaDestination? = null,
)

@Composable
fun ExploreScreen(
    strings: NovaStrings,
    onLaunchPrompt: (String) -> Unit,
    onNavigate: (NovaDestination) -> Unit,
) {
    val isBn = strings.isBn
    val items = if (isBn) {
        listOf(
            ExploreFeatureCard(
                "ভয়েস কথোপকথন",
                "বাংলা বা ইংরেজিতে সরাসরি কথা বলুন এবং Nova-এর কণ্ঠে শুনুন",
                Icons.Filled.GraphicEq,
                targetScreen = NovaDestination.VOICE,
            ),
            ExploreFeatureCard(
                "ছবি ও PDF বিশ্লেষণ",
                "গ্যালারি, ক্যামেরা বা PDF বেছে নিয়ে পৃষ্ঠা প্রিভিউ ও প্রশ্ন করুন",
                Icons.Filled.Description,
                targetScreen = NovaDestination.ANALYSIS,
            ),
            ExploreFeatureCard(
                "বাংলা ⇄ ইংরেজি অনুবাদ",
                "দৈনন্দিন বাক্য বা পড়াশোনার লেখা অনুবাদ করুন",
                Icons.Filled.Translate,
                promptToSend = "এই বাক্যটি সহজ ইংরেজিতে অনুবাদ করো: শিক্ষাই জাতির মেরুদণ্ড।",
            ),
            ExploreFeatureCard(
                "ইমেইল ও লেখালেখি",
                "অফিস বা স্কুলের ইমেইল ও সারাংশ খসড়া তৈরি করুন",
                Icons.Filled.EditNote,
                promptToSend = "একটি পেশাদার ছুটির আবেদনের ইমেইল খসড়া লিখে দাও।",
            ),
            ExploreFeatureCard(
                "পড়াশোনা ও ব্যাখ্যা",
                "কঠিন বিষয় সহজ বাংলায় বুঝে নিন",
                Icons.Filled.School,
                promptToSend = "সৌরজগতের গ্রহগুলো সম্পর্কে সহজ বাংলায় ব্যাখ্যা করো।",
            ),
            ExploreFeatureCard(
                "YouTube খুলুন (বাস্তব কমান্ড)",
                "অ্যান্ড্রয়েড Intent দিয়ে সরাসরি YouTube চালু করে",
                Icons.Filled.PlayCircle,
                promptToSend = "নোভা, YouTube খোলো।",
            ),
            ExploreFeatureCard(
                "Flashlight চালু (বাস্তব কমান্ড)",
                "ফোনের টর্চ হার্ডওয়্যার সরাসরি চালু বা বন্ধ করে",
                Icons.Filled.FlashlightOn,
                promptToSend = "নোভা, Flashlight চালু করো।",
            ),
            ExploreFeatureCard(
                "Alarm সেট (বাস্তব কমান্ড)",
                "সকাল ০৭:০০ সময়ের অ্যালার্ম সেট স্ক্রিন খোলে",
                Icons.Filled.Alarm,
                promptToSend = "নোভা, সকাল 7:00 টায় একটি Alarm সেট করো।",
            ),
            ExploreFeatureCard(
                "Calculator খুলুন (বাস্তব কমান্ড)",
                "দ্রুত হিসাব করতে Calculator চালু করে",
                Icons.Filled.Calculate,
                promptToSend = "নোভা, Calculator খোলো।",
            ),
            ExploreFeatureCard(
                "Google Maps খুলুন (বাস্তব কমান্ড)",
                "সরাসরি Maps অ্যাপ চালু করে",
                Icons.Filled.Map,
                promptToSend = "নোভা, Google Maps খোলো।",
            ),
        )
    } else {
        listOf(
            ExploreFeatureCard(
                "Voice Conversation",
                "Talk in Bengali or English with live Nova voice responses",
                Icons.Filled.GraphicEq,
                targetScreen = NovaDestination.VOICE,
            ),
            ExploreFeatureCard(
                "Image & PDF Analysis",
                "Pick photos, capture via camera, or preview PDF pages",
                Icons.Filled.Description,
                targetScreen = NovaDestination.ANALYSIS,
            ),
            ExploreFeatureCard(
                "Translation Assistant",
                "Translate everyday messages between English and Bengali",
                Icons.Filled.Translate,
                promptToSend = "Translate to Bengali: Technology is most helpful when it stays simple and respectful.",
            ),
            ExploreFeatureCard(
                "Writing & Email Drafts",
                "Draft polite emails, notes, and quick summaries",
                Icons.Filled.EditNote,
                promptToSend = "Write a concise professional email asking for a project status update.",
            ),
            ExploreFeatureCard(
                "Study Helper",
                "Break complex topics into clear explanations",
                Icons.Filled.School,
                promptToSend = "Explain how photosynthesis works in simple steps.",
            ),
            ExploreFeatureCard(
                "Open YouTube (Real Action)",
                "Launches YouTube directly using Android Intent",
                Icons.Filled.PlayCircle,
                promptToSend = "Nova, open YouTube.",
            ),
            ExploreFeatureCard(
                "Toggle Flashlight (Real Action)",
                "Controls your device torch hardware directly",
                Icons.Filled.FlashlightOn,
                promptToSend = "Nova, turn on flashlight.",
            ),
            ExploreFeatureCard(
                "Set Alarm (Real Action)",
                "Opens the Clock app prefilled for 07:00",
                Icons.Filled.Alarm,
                promptToSend = "Nova, set alarm for 7:00.",
            ),
            ExploreFeatureCard(
                "Open Calculator (Real Action)",
                "Launches the device calculator app",
                Icons.Filled.Calculate,
                promptToSend = "Nova, open calculator.",
            ),
            ExploreFeatureCard(
                "Open Google Maps (Real Action)",
                "Launches Google Maps natively",
                Icons.Filled.Map,
                promptToSend = "Nova, open Google Maps.",
            ),
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                text = strings.exploreSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        items(items) { item ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (item.targetScreen != null) {
                            onNavigate(item.targetScreen)
                        } else if (item.promptToSend != null) {
                            onLaunchPrompt(item.promptToSend)
                        }
                    },
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.size(46.dp),
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.title,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(11.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
