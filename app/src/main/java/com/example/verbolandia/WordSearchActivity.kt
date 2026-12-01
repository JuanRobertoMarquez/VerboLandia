package com.example.verbolandia

import android.content.res.ColorStateList
import android.os.Bundle
import android.widget.LinearLayout
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.verbolandia.data.VerbRepository
import com.example.verbolandia.databinding.ActivityWordSearchBinding
import com.example.verbolandia.model.TriadVerbResult
import com.example.verbolandia.model.Verb
import com.example.verbolandia.util.AudioSpeaker
import com.example.verbolandia.wordsearch.WordSearchBoard
import com.example.verbolandia.wordsearch.WordSearchCandidate
import com.example.verbolandia.wordsearch.WordSearchCanvasView
import com.example.verbolandia.wordsearch.WordSearchGenerator
import com.example.verbolandia.wordsearch.WordSearchTargetWord
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WordSearchActivity : AppCompatActivity(), WordSearchCanvasView.OnWordSearchInteractionListener {

    companion object {
        const val EXTRA_LEVEL = "extra_level"
        const val EXTRA_ERROR_MODE = "extra_error_mode"
    }

    private lateinit var binding: ActivityWordSearchBinding
    private lateinit var repository: VerbRepository

    private var currentLevel: String = "ALL"
    private var isErrorMode: Boolean = false
    private var board: WordSearchBoard? = null
    private var currentTenseTitle: String = ""
    private var sessionStartTimeMs: Long = 0L
    private val sessionVerbsMap = mutableMapOf<String, Verb>()
    private val hintedBases = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityWordSearchBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        repository = VerbRepository.getInstance(applicationContext)
        currentLevel = intent.getStringExtra(EXTRA_LEVEL) ?: "ALL"
        isErrorMode = intent.getBooleanExtra(EXTRA_ERROR_MODE, false)

        setupUI()
        loadNewWordSearch()
    }

    private fun setupUI() {
        binding.btnBack.setOnClickListener { finish() }

        binding.wordSearchGrid.listener = this

        binding.btnSoundHint.setOnClickListener {
            val pending = board?.targetWords?.find { !it.isFound }
            if (pending != null) {
                hintedBases.add(pending.base.lowercase())
                AudioSpeaker.speak(this, pending.targetWord, it)
                Snackbar.make(binding.root, getString(R.string.crossword_chip_format, 1, "", pending.targetWord), Snackbar.LENGTH_SHORT).show()
            }
        }

        binding.btnPhoneticHint.setOnClickListener {
            val pending = board?.targetWords?.find { !it.isFound }
            if (pending != null) {
                hintedBases.add(pending.base.lowercase())
                binding.wordSearchGrid.showHintForWord(pending)
                Snackbar.make(
                    binding.root,
                    getString(R.string.wordsearch_hint_revealed, pending.base.uppercase(), pending.startRow + 1),
                    Snackbar.LENGTH_SHORT
                ).show()
            }
        }

        binding.btnRestart.setOnClickListener {
            loadNewWordSearch()
        }
    }

    private fun loadNewWordSearch() {
        sessionStartTimeMs = System.currentTimeMillis()
        hintedBases.clear()
        lifecycleScope.launch {
            val isPast = kotlin.random.Random.nextBoolean()
            currentTenseTitle = if (isPast) {
                getString(R.string.wordsearch_tense_past_simple)
            } else {
                getString(R.string.wordsearch_tense_past_participle)
            }
            binding.tvTargetTenseSubtitle.text = getString(R.string.wordsearch_target_tense_format, currentTenseTitle)

            val candidates = withContext(Dispatchers.IO) {
                fetchCandidates(currentLevel, isPast)
            }

            if (candidates.isEmpty()) {
                Snackbar.make(binding.root, R.string.snackbar_no_weak_verbs, Snackbar.LENGTH_SHORT).show()
                if (isErrorMode) finish()
                return@launch
            }

            val targetWordsCount = if (isErrorMode) {
                candidates.size.coerceIn(1, 6)
            } else {
                if (candidates.size >= 6) 6 else candidates.size.coerceAtLeast(1)
            }
            val newBoard = withContext(Dispatchers.Default) {
                WordSearchGenerator.generate(
                    candidates = candidates,
                    targetCount = targetWordsCount,
                    targetTenseTitle = currentTenseTitle,
                    gridSize = WordSearchGenerator.DEFAULT_GRID_SIZE
                )
            }

            board = newBoard
            binding.wordSearchGrid.setBoard(newBoard)
            setupChips(newBoard)
            updateCounterUI()

            // Reset live tracing text and grammar pill
            binding.tvLiveTracing.text = getString(R.string.wordsearch_tracing_idle)
            if (newBoard.targetWords.isNotEmpty()) {
                val firstWord = newBoard.targetWords.first()
                updateGrammarPill(firstWord)
            }
        }
    }

    private suspend fun fetchCandidates(level: String, isPast: Boolean): List<WordSearchCandidate> {
        val pool = if (isErrorMode) {
            repository.getErrorVerbs()
        } else {
            val allVerbs = repository.getCatalogVerbs(category = "ALL", level = level)
            if (level.equals("ALL", ignoreCase = true)) {
                allVerbs.filter { it.isIrregular || it.isCommon }
            } else {
                allVerbs
            }
        }
        val selected = pool.shuffled().take(35)

        val list = mutableListOf<WordSearchCandidate>()
        for (v in selected) {
            sessionVerbsMap[v.base.lowercase()] = v
            val word = if (isPast) v.past.uppercase() else v.pastParticiple.uppercase()
            if (word.length in 3..12 && word.all { it.isLetter() }) {
                val phon = if (isPast) {
                    if (v.ipaBase.isNotEmpty() && v.ipaPast.isNotEmpty()) getString(R.string.phonetic_transition_format, v.ipaBase, v.ipaPast) else ""
                } else {
                    if (v.ipaBase.isNotEmpty() && v.ipaParticiple.isNotEmpty()) getString(R.string.phonetic_transition_format, v.ipaBase, v.ipaParticiple) else ""
                }
                val tenseLabel = if (isPast) getString(R.string.wordsearch_tense_past_simple) else getString(R.string.wordsearch_tense_past_participle)

                list.add(
                    WordSearchCandidate(
                        verbId = v.id,
                        base = v.base,
                        targetWord = word,
                        tenseLabel = tenseLabel,
                        spanishMeaning = v.spanishMeaning,
                        phoneticTip = phon,
                        commonErrorTip = v.commonErrorTip
                    )
                )
            }
        }
        return list
    }

    private val targetChipButtons = mutableListOf<MaterialButton>()

    private fun setupChips(board: WordSearchBoard) {
        binding.layoutTargetChips.removeAllViews()
        targetChipButtons.clear()

        val density = resources.displayMetrics.density
        val gapPx = (6 * density).toInt()
        val heightPx = (36 * density).toInt()

        // Organize words in 2-column Swiss Grid rows (same visual grid as Verb Filter)
        val rows = board.targetWords.chunked(2)
        rows.forEachIndexed { rowIndex, rowWords ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (rowIndex > 0) topMargin = gapPx
                }
            }

            rowWords.forEachIndexed { colIndex, target ->
                val chip = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    layoutParams = LinearLayout.LayoutParams(0, heightPx, 1f).apply {
                        if (colIndex > 0) marginStart = gapPx
                    }
                    insetTop = 0
                    insetBottom = 0
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding((8 * density).toInt(), 0, (8 * density).toInt(), 0)
                    textSize = 12f
                    text = getString(R.string.wordsearch_word_item_format, target.base.uppercase(), target.targetWord)
                    cornerRadius = (8 * density).toInt()

                    setOnClickListener {
                        AudioSpeaker.speak(this@WordSearchActivity, target.targetWord)
                        updateGrammarPill(target)
                    }
                }
                targetChipButtons.add(chip)
                rowLayout.addView(chip)
            }

            if (rowWords.size == 1) {
                val spacer = android.view.View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, heightPx, 1f).apply {
                        marginStart = gapPx
                    }
                }
                rowLayout.addView(spacer)
            }

            binding.layoutTargetChips.addView(rowLayout)
        }
        updateChipsUI()
    }

    private fun updateChipsUI() {
        val b = board ?: return
        val successColor = ContextCompat.getColor(this, R.color.success)
        val onSuccessColor = ContextCompat.getColor(this, R.color.on_success)
        val surfaceColor = ContextCompat.getColor(this, R.color.surface_container_low)
        val outlineColor = ContextCompat.getColor(this, R.color.outline_variant)
        val onSurfaceColor = ContextCompat.getColor(this, R.color.on_surface)

        targetChipButtons.forEachIndexed { i, chip ->
            val word = b.targetWords.getOrNull(i) ?: return@forEachIndexed
            if (word.isFound) {
                chip.backgroundTintList = ColorStateList.valueOf(successColor)
                chip.setTextColor(onSuccessColor)
                chip.strokeColor = ColorStateList.valueOf(successColor)
                chip.setIconResource(R.drawable.ic_check)
                chip.iconTint = ColorStateList.valueOf(onSuccessColor)
            } else {
                chip.backgroundTintList = ColorStateList.valueOf(surfaceColor)
                chip.setTextColor(onSurfaceColor)
                chip.strokeColor = ColorStateList.valueOf(outlineColor)
                chip.icon = null
            }
        }
    }

    private fun updateCounterUI() {
        val b = board ?: return
        val found = b.targetWords.count { it.isFound }
        binding.tvFoundCounter.text = getString(R.string.minigame_counter_compact_format, found, b.targetWords.size)
    }

    private fun updateGrammarPill(target: WordSearchTargetWord) {
        val phonStr = if (target.phoneticTip.isNotEmpty()) " (${target.phoneticTip})" else ""
        binding.tvPillVerb.text = getString(
            R.string.wordsearch_pill_verb_format,
            target.base.uppercase(),
            target.targetWord,
            target.spanishMeaning,
            phonStr
        )
        binding.tvPillExplanation.text = if (target.commonErrorTip.isNotEmpty()) {
            target.commonErrorTip
        } else {
            getString(R.string.wordsearch_pill_default_explanation)
        }
    }

    // WordSearchCanvasView.OnWordSearchInteractionListener
    override fun onWordTracing(tracedWord: String) {
        val formatted = tracedWord.toList().joinToString(" - ")
        binding.tvLiveTracing.text = getString(R.string.wordsearch_tracing_format, formatted)
    }

    override fun onWordFound(targetWord: WordSearchTargetWord) {
        AudioSpeaker.speak(this, targetWord.targetWord)

        lifecycleScope.launch(Dispatchers.IO) {
            repository.recordPracticeAttempt(targetWord.base, true, "Sopa de Tiempos")
        }

        Snackbar.make(binding.root, getString(R.string.wordsearch_found_toast, targetWord.targetWord), Snackbar.LENGTH_SHORT).show()
        updateChipsUI()
        updateCounterUI()
        updateGrammarPill(targetWord)
        binding.tvLiveTracing.text = getString(R.string.wordsearch_tracing_idle)

        val b = board ?: return
        if (b.isAllFound()) {
            showVictoryDialog()
        }
    }

    override fun onTracingCancelled() {
        binding.tvLiveTracing.text = getString(R.string.wordsearch_tracing_idle)
    }

    private fun showVictoryDialog() {
        val b = board ?: return
        val elapsedSec = maxOf(1, ((System.currentTimeMillis() - sessionStartTimeMs) / 1000).toInt())
        var streak = 0
        var maxStreak = 0
        val results = ArrayList<TriadVerbResult>()

        for (target in b.targetWords) {
            val isClean = !hintedBases.contains(target.base.lowercase())
            if (isClean) {
                streak++
                if (streak > maxStreak) maxStreak = streak
            } else {
                streak = 0
            }
            val verb = sessionVerbsMap[target.base.lowercase()] ?: Verb(
                base = target.base,
                thirdPerson = target.base,
                past = target.targetWord.lowercase(),
                pastParticiple = target.targetWord.lowercase(),
                gerund = target.base,
                spanishMeaning = target.spanishMeaning
            )
            results.add(TriadVerbResult(verb = verb, isCorrect = isClean))
        }

        val correctCount = results.count { it.isCorrect }
        val comboBonus = maxStreak * 5
        val totalExp = (correctCount * 15) + comboBonus

        QuickTriadSummaryActivity.launch(
            activity = this,
            gameTitle = getString(R.string.mod_wordsearch_title),
            retryClassName = WordSearchActivity::class.java.name,
            retryLevel = currentLevel,
            retryErrorMode = isErrorMode,
            exp = totalExp,
            correct = correctCount,
            total = results.size.coerceAtLeast(1),
            maxStreak = maxStreak,
            timeSeconds = elapsedSec,
            comboBonus = comboBonus,
            results = results
        )
    }
}
