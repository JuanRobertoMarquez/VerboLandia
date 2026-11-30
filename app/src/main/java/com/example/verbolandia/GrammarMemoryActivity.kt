package com.example.verbolandia

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import com.example.verbolandia.data.VerbRepository
import com.example.verbolandia.databinding.ActivityGrammarMemoryBinding
import com.example.verbolandia.memory.MemoryCardAdapter
import com.example.verbolandia.memory.MemoryCardRole
import com.example.verbolandia.memory.MemoryFlipResult
import com.example.verbolandia.memory.MemoryGameEngine
import com.example.verbolandia.model.TriadVerbResult
import com.example.verbolandia.model.Verb
import com.example.verbolandia.util.AudioSpeaker
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GrammarMemoryActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_LEVEL = "extra_level"
        const val EXTRA_ERROR_MODE = "extra_error_mode"
    }

    private lateinit var binding: ActivityGrammarMemoryBinding
    private lateinit var repository: VerbRepository
    private lateinit var adapter: MemoryCardAdapter

    private var currentLevel: String = "ALL"
    private var isErrorMode: Boolean = false
    private var gameEngine: MemoryGameEngine? = null
    private var isProcessingFlip = false
    private var sessionStartTimeMs: Long = 0L
    private val sessionVerbsMap = mutableMapOf<String, Verb>()
    private val missedBases = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityGrammarMemoryBinding.inflate(layoutInflater)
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
        loadNewMemoryGame()
    }

    private fun setupUI() {
        binding.btnBack.setOnClickListener { finish() }

        binding.tvMemorySubtitle.text = if (isErrorMode) {
            getString(R.string.mode_error_review_subtitle)
        } else {
            getString(R.string.memory_subtitle_format, currentLevel)
        }

        binding.rvCards.layoutManager = GridLayoutManager(this, 3)
        adapter = MemoryCardAdapter(emptyList()) { position ->
            handleCardClick(position)
        }
        binding.rvCards.adapter = adapter
        binding.rvCards.itemAnimator = null
        binding.rvCards.post {
            updateMemoryCardHeights()
        }

        binding.btnAudioHint.setOnClickListener {
            val engine = gameEngine ?: return@setOnClickListener
            val targetVerb = engine.getUnmatchedPairVerb()
            if (targetVerb != null) {
                val wordToSpeak = if (engine.isPastTense) targetVerb.past else targetVerb.pastParticiple
                AudioSpeaker.speak(this, wordToSpeak, it)
                Snackbar.make(
                    binding.root,
                    getString(R.string.memory_match_success_format, "${targetVerb.base.uppercase()} ($wordToSpeak)"),
                    Snackbar.LENGTH_SHORT
                ).show()
            }
        }

        binding.btnShuffle.setOnClickListener {
            val engine = gameEngine ?: return@setOnClickListener
            engine.shuffleUnmatchedCards()
            adapter.notifyDataSetChanged()
            Snackbar.make(binding.root, R.string.memory_btn_shuffle, Snackbar.LENGTH_SHORT).show()
        }

        binding.btnRestart.setOnClickListener {
            loadNewMemoryGame()
        }
    }

    private fun loadNewMemoryGame() {
        sessionStartTimeMs = System.currentTimeMillis()
        missedBases.clear()
        lifecycleScope.launch {
            val isPast = kotlin.random.Random.nextBoolean()
            val tenseTitle = if (isPast) {
                getString(R.string.wordsearch_tense_past_simple)
            } else {
                getString(R.string.wordsearch_tense_past_participle)
            }
            binding.tvTargetTensePill.text = getString(R.string.memory_target_tense_format, tenseTitle)

            val verbs = withContext(Dispatchers.IO) {
                val pool = if (isErrorMode) {
                    repository.getErrorVerbs()
                } else {
                    val all = repository.getCatalogVerbs(category = "ALL", level = currentLevel)
                    if (currentLevel.equals("ALL", ignoreCase = true)) {
                        all.filter { it.isIrregular || it.isCommon }
                    } else {
                        all
                    }
                }
                pool.shuffled()
            }
            verbs.forEach { sessionVerbsMap[it.base.lowercase()] = it }

            if (verbs.isEmpty() || (!isErrorMode && verbs.size < 6)) {
                Snackbar.make(binding.root, R.string.snackbar_no_weak_verbs, Snackbar.LENGTH_SHORT).show()
                if (isErrorMode) finish()
                return@launch
            }

            val engine = MemoryGameEngine(
                verbs = verbs,
                targetTenseLabel = tenseTitle,
                isPastTense = isPast
            )
            gameEngine = engine
            val levelLabel = when {
                isErrorMode -> getString(R.string.mode_error_review_subtitle)
                currentLevel.equals("RANDOM", ignoreCase = true) -> getString(R.string.level_label_random)
                currentLevel.equals("BASIC", ignoreCase = true) -> getString(R.string.level_label_basic)
                currentLevel.equals("INTERMEDIATE", ignoreCase = true) -> getString(R.string.level_label_inter)
                currentLevel.equals("ADVANCED", ignoreCase = true) -> getString(R.string.level_label_adv)
                else -> currentLevel
            }
            binding.tvMemorySubtitle.text = getString(R.string.memory_subtitle_dynamic_format, levelLabel, engine.pairsTotal)
            isProcessingFlip = false
            adapter.updateCards(engine.cards)
            binding.rvCards.post { updateMemoryCardHeights() }
            updateBadgesUI()
        }
    }

    private fun updateMemoryCardHeights() {
        val totalHeight = binding.rvCards.height
        if (totalHeight > 0) {
            val rows = ((adapter.itemCount + 2) / 3).coerceIn(1, 4)
            val marginPx = (resources.displayMetrics.density * 10).toInt()
            val cardHeight = ((totalHeight / rows) - marginPx).coerceAtMost((totalHeight / 2) - marginPx)
            if (cardHeight > 0) {
                adapter.updateCardHeight(cardHeight)
            }
        }
    }

    private fun handleCardClick(position: Int) {
        if (isProcessingFlip) return
        val engine = gameEngine ?: return

        when (val result = engine.onCardSelected(position)) {
            is MemoryFlipResult.Ignored -> {
                // Do nothing
            }
            is MemoryFlipResult.FirstCardFlipped -> {
                adapter.notifyItemChanged(position)
            }
            is MemoryFlipResult.MatchFound -> {
                adapter.notifyItemChanged(position)
                val baseWord = result.card1.verbBase
                val conjugatedWord = if (result.card1.role == MemoryCardRole.CONJUGATED_FORM) {
                    result.card1.displayText
                } else {
                    result.card2.displayText
                }
                AudioSpeaker.speak(this, "$baseWord, $conjugatedWord")

                lifecycleScope.launch(Dispatchers.IO) {
                    repository.recordPracticeAttempt(result.card1.verbBase, true, "Memorama gramatical")
                }

                updateBadgesUI()
                Snackbar.make(
                    binding.root,
                    getString(R.string.memory_match_success_format, "${baseWord.uppercase()} · $conjugatedWord"),
                    Snackbar.LENGTH_SHORT
                ).show()

                if (engine.isGameFinished) {
                    showVictoryDialog()
                }
            }
            is MemoryFlipResult.NoMatch -> {
                missedBases.add(result.card1.verbBase.lowercase())
                missedBases.add(result.card2.verbBase.lowercase())
                isProcessingFlip = true
                adapter.isInteractionLocked = true
                adapter.notifyItemChanged(position)
                updateBadgesUI()

                // Turn both cards face down after 800ms
                val idx1 = engine.cards.indexOfFirst { it.id == result.card1.id }
                val idx2 = engine.cards.indexOfFirst { it.id == result.card2.id }

                Handler(Looper.getMainLooper()).postDelayed({
                    engine.turnCardsFaceDown(idx1, idx2)
                    if (idx1 >= 0) adapter.notifyItemChanged(idx1)
                    if (idx2 >= 0) adapter.notifyItemChanged(idx2)
                    isProcessingFlip = false
                    adapter.isInteractionLocked = false
                }, 800)
            }
        }
    }

    private fun updateBadgesUI() {
        val engine = gameEngine ?: return
        binding.tvPairsCounter.text = getString(R.string.memory_pairs_counter_format, engine.pairsFound, engine.pairsTotal)
        binding.tvStreakCounter.text = getString(R.string.memory_streak_format, engine.streak)
    }

    private fun showVictoryDialog() {
        val engine = gameEngine ?: return
        val elapsedSec = maxOf(1, ((System.currentTimeMillis() - sessionStartTimeMs) / 1000).toInt())
        val uniqueBases = engine.cards.map { it.verbBase.lowercase() }.distinct()
        val results = ArrayList<TriadVerbResult>()

        for (base in uniqueBases) {
            val verb = sessionVerbsMap[base] ?: Verb(
                base = base,
                thirdPerson = base,
                past = base,
                pastParticiple = base,
                gerund = base
            )
            val isClean = !missedBases.contains(base)
            results.add(TriadVerbResult(verb = verb, isCorrect = isClean))
        }

        val correctCount = results.count { it.isCorrect }
        val comboBonus = engine.maxStreak * 5
        val totalExp = (engine.pairsTotal * 15) + comboBonus

        QuickTriadSummaryActivity.launch(
            activity = this,
            gameTitle = getString(R.string.mod_memory_title),
            retryClassName = GrammarMemoryActivity::class.java.name,
            retryLevel = currentLevel,
            retryErrorMode = isErrorMode,
            exp = totalExp,
            correct = correctCount,
            total = results.size.coerceAtLeast(1),
            maxStreak = engine.maxStreak,
            timeSeconds = elapsedSec,
            comboBonus = comboBonus,
            results = results
        )
    }
}
