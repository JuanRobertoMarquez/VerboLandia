package com.example.verbolandia

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.verbolandia.adapter.TriadSummaryAdapter
import com.example.verbolandia.data.VerbRepository
import com.example.verbolandia.databinding.ActivityQuickTriadSummaryBinding
import com.example.verbolandia.model.TriadVerbResult
import kotlinx.coroutines.launch

class QuickTriadSummaryActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_EXP = "extra_exp"
        const val EXTRA_CORRECT = "extra_correct"
        const val EXTRA_TOTAL = "extra_total"
        const val EXTRA_MAX_STREAK = "extra_max_streak"
        const val EXTRA_TIME_SECONDS = "extra_time_seconds"
        const val EXTRA_COMBO_BONUS = "extra_combo_bonus"
        const val EXTRA_RESULTS = "extra_results"
        const val EXTRA_GAME_TITLE = "extra_game_title"
        const val EXTRA_RETRY_CLASS = "extra_retry_class"
        const val EXTRA_RETRY_LEVEL = "extra_retry_level"
        const val EXTRA_RETRY_ERROR_MODE = "extra_retry_error_mode"

        fun launch(
            activity: Activity,
            gameTitle: String,
            retryClassName: String,
            retryLevel: String? = null,
            retryErrorMode: Boolean = false,
            exp: Int,
            correct: Int,
            total: Int,
            maxStreak: Int,
            timeSeconds: Int,
            comboBonus: Int,
            results: ArrayList<TriadVerbResult>
        ) {
            val intent = Intent(activity, QuickTriadSummaryActivity::class.java).apply {
                putExtra(EXTRA_GAME_TITLE, gameTitle)
                putExtra(EXTRA_RETRY_CLASS, retryClassName)
                if (!retryLevel.isNullOrBlank()) {
                    putExtra(EXTRA_RETRY_LEVEL, retryLevel)
                }
                putExtra(EXTRA_RETRY_ERROR_MODE, retryErrorMode)
                putExtra(EXTRA_EXP, exp)
                putExtra(EXTRA_CORRECT, correct)
                putExtra(EXTRA_TOTAL, total)
                putExtra(EXTRA_MAX_STREAK, maxStreak)
                putExtra(EXTRA_TIME_SECONDS, timeSeconds)
                putExtra(EXTRA_COMBO_BONUS, comboBonus)
                putExtra(EXTRA_RESULTS, results)
            }
            activity.startActivity(intent)
            activity.finish()
        }
    }

    private lateinit var binding: ActivityQuickTriadSummaryBinding
    private lateinit var repository: VerbRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityQuickTriadSummaryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                systemBars.bottom
            )
            insets
        }

        repository = VerbRepository.getInstance(this)

        bindData()
        setupListeners()
        loadMasteryLevel()
        com.example.verbolandia.widget.VerbAppWidgetProvider.updateAllWidgets(this)
    }

    @Suppress("DEPRECATION", "UNCHECKED_CAST")
    @SuppressLint("SetTextI18n", "DefaultLocale")
    private fun bindData() {
        val exp = intent.getIntExtra(EXTRA_EXP, 100)
        val correct = intent.getIntExtra(EXTRA_CORRECT, 0)
        val total = intent.getIntExtra(EXTRA_TOTAL, 10)
        val maxStreak = intent.getIntExtra(EXTRA_MAX_STREAK, 0)
        val timeSec = intent.getIntExtra(EXTRA_TIME_SECONDS, 60)
        val comboBonus = intent.getIntExtra(EXTRA_COMBO_BONUS, 25)

        val results = intent.getSerializableExtra(EXTRA_RESULTS) as? ArrayList<TriadVerbResult> ?: arrayListOf()

        val gameTitle = intent.getStringExtra(EXTRA_GAME_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: getString(R.string.triad_summary_nav_title)
        binding.tvSummaryNavTitle.text = gameTitle.uppercase()

        // 1. Trophy & EXP
        binding.tvSummaryExpGained.text = getString(R.string.triad_exp_gained_format, exp)
        binding.tvSummaryComboBonus.text = getString(R.string.triad_combo_bonus_format, comboBonus)

        val accuracyPct = if (total > 0) (correct * 100) / total else 0
        if (accuracyPct >= 80) {
            binding.tvSummaryHeadline.text = getString(R.string.triad_headline_flawless)
            binding.tvSummarySubheader.text = getString(R.string.triad_sub_flawless)
        } else if (accuracyPct >= 50) {
            binding.tvSummaryHeadline.text = getString(R.string.triad_headline_good)
            binding.tvSummarySubheader.text = getString(R.string.triad_sub_good)
        } else {
            binding.tvSummaryHeadline.text = getString(R.string.triad_headline_keep_going)
            binding.tvSummarySubheader.text = getString(R.string.triad_sub_keep_going)
        }

        // 2. Metrics
        binding.tvSummaryAccuracyPct.text = getString(R.string.percentage_format, accuracyPct)
        binding.tvSummaryAccuracyCount.text = getString(R.string.triad_accuracy_compact_format, correct, total)

        binding.tvSummaryMaxStreak.text = getString(R.string.triad_streak_format, maxStreak)
        binding.tvSummaryStreakLabel.text = if (maxStreak >= 4) getString(R.string.triad_streak_hot) else getString(R.string.triad_streak_warming)

        val mins = timeSec / 60
        val secs = timeSec % 60
        binding.tvSummaryTime.text = String.format("%02d:%02d", mins, secs)
        val avgSecPerVerb = if (total > 0) timeSec / total else 0
        binding.tvSummarySpeedPace.text = getString(R.string.triad_pace_format, avgSecPerVerb)

        // 3. Verb Radiography List
        binding.rvSummaryVerbs.layoutManager = LinearLayoutManager(this)
        binding.rvSummaryVerbs.adapter = TriadSummaryAdapter(results)
    }

    private fun setupListeners() {
        binding.btnSummaryClose.setOnClickListener {
            finish()
        }

        binding.btnMainMenu.setOnClickListener {
            finish()
        }

        binding.btnRetrySession.setOnClickListener {
            val retryClassName = intent.getStringExtra(EXTRA_RETRY_CLASS)
            val retryClass = try {
                if (!retryClassName.isNullOrBlank()) Class.forName(retryClassName) else QuickTriadActivity::class.java
            } catch (_: ClassNotFoundException) {
                QuickTriadActivity::class.java
            }
            val retryIntent = Intent(this, retryClass).apply {
                val retryLevel = intent.getStringExtra(EXTRA_RETRY_LEVEL)
                if (!retryLevel.isNullOrBlank()) {
                    putExtra("extra_level", retryLevel)
                }
                if (intent.getBooleanExtra(EXTRA_RETRY_ERROR_MODE, false)) {
                    putExtra("extra_error_mode", true)
                }
            }
            startActivity(retryIntent)
            finish()
        }

        binding.btnSummaryShare.setOnClickListener {
            shareSummary()
        }
    }

    private fun shareSummary() {
        val exp = intent.getIntExtra(EXTRA_EXP, 0)
        val correct = intent.getIntExtra(EXTRA_CORRECT, 0)
        val total = intent.getIntExtra(EXTRA_TOTAL, 10)
        val maxStreak = intent.getIntExtra(EXTRA_MAX_STREAK, 0)
        val accuracyPct = if (total > 0) (correct * 100) / total else 0

        val gameTitle = intent.getStringExtra(EXTRA_GAME_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: getString(R.string.mod_1_title)
        val shareText = getString(R.string.summary_share_text_format, gameTitle, correct, total, accuracyPct, maxStreak, exp)

        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, shareText)
            type = "text/plain"
        }
        startActivity(Intent.createChooser(sendIntent, getString(R.string.triad_share_chooser_title)))
    }

    @SuppressLint("SetTextI18n")
    private fun loadMasteryLevel() {
        lifecycleScope.launch {
            val summary = repository.getProgressSummary()
            val masteredVerbs = summary.masteredVerbsCount

            // Calculate level (1 level per 10 mastered verbs or exp scale)
            val userLevel = (masteredVerbs / 10) + 1
            val currentLevelExp = (masteredVerbs % 10) * 80 + 120
            val maxLevelExp = 1000

            binding.tvMasteryBadge.text = getString(R.string.triad_mastery_level_format, userLevel)
            binding.tvMasteryExpFraction.text = getString(R.string.triad_mastery_fraction_format, currentLevelExp, maxLevelExp)
            binding.progressMastery.progress = ((currentLevelExp.toFloat() / maxLevelExp) * 100).toInt()

            val remaining = (maxLevelExp - currentLevelExp).coerceAtLeast(0)
            binding.tvMasteryNextLevelTip.text = getString(R.string.triad_mastery_next_level_format, remaining, userLevel + 1)
        }
    }
}
