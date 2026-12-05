package com.example.verbolandia

import android.os.Bundle
import android.os.CountDownTimer
import android.view.HapticFeedbackConstants
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.verbolandia.adapter.BatteryCardAdapter
import com.example.verbolandia.adapter.BatteryCardItem
import com.example.verbolandia.data.VerbRepository
import com.example.verbolandia.databinding.ActivityReinforcementBatteryBinding
import com.example.verbolandia.model.TriadVerbResult
import com.example.verbolandia.model.Verb
import com.example.verbolandia.util.AudioSpeaker
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReinforcementBatteryActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_LEVEL = "extra_level"
        const val EXTRA_ERROR_MODE = "extra_error_mode"
        private const val TOTAL_CARDS = 18
        private const val VISIBLE_HAND_SIZE = 6
        private const val SESSION_DURATION_MS = 180_000L
    }

    private lateinit var binding: ActivityReinforcementBatteryBinding
    private lateinit var verbRepo: VerbRepository
    private lateinit var cardAdapter: BatteryCardAdapter

    private var currentLevel: String = "ALL"
    private var isErrorMode: Boolean = false

    private val drawQueue = ArrayDeque<BatteryCardItem>()
    private val allDeckItems = mutableListOf<BatteryCardItem>()
    private val sessionResults = ArrayList<TriadVerbResult>()

    private var selectedSlot: Int? = null // 1 = V1, 2 = V2, 3 = V3
    private var placedCount = 0
    private var v1Placed = 0
    private var v2Placed = 0
    private var v3Placed = 0
    private var comboCount = 0
    private var maxComboCount = 0

    private var timer: CountDownTimer? = null
    private var timeRemainingMs = SESSION_DURATION_MS
    private var sessionStartTimeMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityReinforcementBatteryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        verbRepo = VerbRepository.getInstance(this)
        currentLevel = intent.getStringExtra(EXTRA_LEVEL) ?: "ALL"
        isErrorMode = intent.getBooleanExtra(EXTRA_ERROR_MODE, false)
        AudioSpeaker.init(this)

        setupUI()
        setupListeners()
        loadSolitaireDeck()
    }

    private fun setupUI() {
        cardAdapter = BatteryCardAdapter { item, position ->
            handleCardTapped(item, position)
        }

        binding.rvOptionCards.apply {
            layoutManager = GridLayoutManager(this@ReinforcementBatteryActivity, 2)
            adapter = cardAdapter
            itemAnimator = null
        }

        binding.rvOptionCards.post {
            updateOptionCardHeights()
        }

        updateHeaderAndCounters()
        updateContainerHighlights()
    }

    private fun updateOptionCardHeights() {
        val totalHeight = binding.rvOptionCards.height
        if (totalHeight > 0) {
            val marginPx = (resources.displayMetrics.density * 10).toInt()
            val calculatedHeight = (totalHeight / 3) - marginPx
            if (calculatedHeight > 0) {
                cardAdapter.updateItemHeight(calculatedHeight)
            }
        }
    }

    private fun setupListeners() {
        // Direct exit without warning dialog per user request
        binding.btnClose.setOnClickListener {
            finish()
        }

        binding.capsule1.setOnClickListener { handleContainerTapped(1, it) }
        binding.capsule2.setOnClickListener { handleContainerTapped(2, it) }
        binding.capsule3.setOnClickListener { handleContainerTapped(3, it) }
    }

    private fun loadSolitaireDeck() {
        lifecycleScope.launch {
            val deck = withContext(Dispatchers.IO) {
                if (isErrorMode) {
                    val errorVerbs = verbRepo.getErrorVerbs().shuffled()
                    val errorItems = mutableListOf<BatteryCardItem>()
                    var idx = 0
                    for (verb in errorVerbs) {
                        val candidateForms = linkedMapOf<String, Pair<String, Int>>()
                        candidateForms.putIfAbsent(verb.base.lowercase(), verb.base to 1)
                        candidateForms.putIfAbsent(verb.past.lowercase(), verb.past to 2)
                        candidateForms.putIfAbsent(verb.pastParticiple.lowercase(), verb.pastParticiple to 3)
                        for ((word, tense) in candidateForms.values.shuffled()) {
                            if (errorItems.size >= TOTAL_CARDS) break
                            errorItems.add(
                                BatteryCardItem(
                                    id = "sol_err_${idx++}_${verb.base}",
                                    verb = verb,
                                    word = word,
                                    targetTense = tense
                                )
                            )
                        }
                        if (errorItems.size >= TOTAL_CARDS) break
                    }
                    errorItems.shuffled()
                } else {
                    val allVerbs = verbRepo.getCatalogVerbs(category = "ALL", level = currentLevel)
                    // Prefer verbs with 3 unambiguously distinct forms (V1 != V2 != V3)
                    val unambiguous = allVerbs.filter {
                        !it.base.equals(it.past, ignoreCase = true) &&
                            !it.past.equals(it.pastParticiple, ignoreCase = true) &&
                            !it.base.equals(it.pastParticiple, ignoreCase = true)
                    }.shuffled()

                    val selectedVerbs = if (unambiguous.size >= TOTAL_CARDS) {
                        unambiguous.take(TOTAL_CARDS)
                    } else {
                        (unambiguous + allVerbs.filterNot { u -> unambiguous.any { it.base == u.base } }.shuffled())
                            .take(TOTAL_CARDS)
                    }

                    // Assign balanced tenses across up to 18 distinct verbs
                    val count = selectedVerbs.size
                    val tenseAssignments = (0 until count).map { (it % 3) + 1 }.shuffled()
                    selectedVerbs.zip(tenseAssignments).mapIndexed { index, (verb, tense) ->
                        val word = when (tense) {
                            1 -> verb.base
                            2 -> verb.past
                            else -> verb.pastParticiple
                        }
                        BatteryCardItem(
                            id = "sol_${index}_${verb.base}",
                            verb = verb,
                            word = word,
                            targetTense = tense
                        )
                    }.shuffled()
                }
            }

            if (deck.isEmpty()) {
                finish()
                return@launch
            }

            allDeckItems.clear()
            allDeckItems.addAll(deck)
            drawQueue.clear()

            val initialHand = deck.take(VISIBLE_HAND_SIZE)
            deck.drop(VISIBLE_HAND_SIZE).forEach { drawQueue.addLast(it) }

            binding.progressBattery.max = deck.size
            cardAdapter.submitList(initialHand)
            binding.rvOptionCards.post { updateOptionCardHeights() }

            sessionStartTimeMs = System.currentTimeMillis()
            startTimer()
            updateHeaderAndCounters()
        }
    }

    private fun handleCardTapped(item: BatteryCardItem, position: Int) {
        if (position == RecyclerView.NO_POSITION || item.isEmptySlot) return

        val activeContainer = selectedSlot
        if (activeContainer != null) {
            attemptPlacement(item, position, activeContainer)
        } else {
            val nextSelection = if (cardAdapter.getSelectedPosition() == position) {
                RecyclerView.NO_POSITION
            } else {
                position
            }
            cardAdapter.setSelectedPosition(nextSelection)
        }
    }

    private fun handleContainerTapped(tenseSlot: Int, view: android.view.View) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        val selectedItem = cardAdapter.getSelectedItem()
        val selectedPos = cardAdapter.getSelectedPosition()

        if (selectedItem != null && selectedPos != RecyclerView.NO_POSITION) {
            attemptPlacement(selectedItem, selectedPos, tenseSlot)
        } else {
            selectedSlot = if (selectedSlot == tenseSlot) null else tenseSlot
            updateContainerHighlights()
        }
    }

    private fun attemptPlacement(item: BatteryCardItem, position: Int, targetContainer: Int) {
        if (item.targetTense == targetContainer) {
            // Correct placement!
            placedCount++
            comboCount++
            maxComboCount = maxOf(maxComboCount, comboCount)

            when (targetContainer) {
                1 -> v1Placed++
                2 -> v2Placed++
                3 -> v3Placed++
            }

            // Speak verb pronunciation upon placing in the right container
            AudioSpeaker.speak(this, item.word)

            sessionResults.add(
                TriadVerbResult(
                    verb = item.verb,
                    isCorrect = !item.hadError
                )
            )

            lifecycleScope.launch(Dispatchers.IO) {
                verbRepo.recordPracticeAttempt(item.verb.base, !item.hadError, "Batería de refuerzo")
            }

            // Draw the next card immediately underneath this slot
            val nextCard = if (drawQueue.isNotEmpty()) drawQueue.removeFirst() else null
            cardAdapter.replaceAt(position, nextCard)
            cardAdapter.setSelectedPosition(RecyclerView.NO_POSITION)

            updateHeaderAndCounters()

            if (placedCount >= allDeckItems.size) {
                timer?.cancel()
                launchSummaryScreen()
            }
        } else {
            // Wrong container
            item.hadError = true
            comboCount = 0
            updateHeaderAndCounters()

            val holder = binding.rvOptionCards.findViewHolderForAdapterPosition(position)
                as? BatteryCardAdapter.ViewHolder
            holder?.shakeAndHighlightError()

            lifecycleScope.launch(Dispatchers.IO) {
                verbRepo.recordPracticeAttempt(item.verb.base, false, "Batería de refuerzo")
            }

            Snackbar.make(binding.root, R.string.battery_solitaire_wrong_slot, Snackbar.LENGTH_SHORT).show()
        }
    }

    private fun updateContainerHighlights() {
        val primaryColor = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary, 0)
        val outlineColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant, 0)
        val surfaceLow = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceContainerLow, 0)
        val surfaceHigh = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceContainerHigh, 0)

        fun styleCard(card: MaterialCardView, isSelected: Boolean) {
            card.strokeColor = if (isSelected) primaryColor else outlineColor
            card.strokeWidth = dpToPx(if (isSelected) 2.5f else 1.5f)
            card.setCardBackgroundColor(if (isSelected) surfaceHigh else surfaceLow)
        }

        styleCard(binding.capsule1, selectedSlot == 1)
        styleCard(binding.capsule2, selectedSlot == 2)
        styleCard(binding.capsule3, selectedSlot == 3)
    }

    private fun updateHeaderAndCounters() {
        val total = if (allDeckItems.isNotEmpty()) allDeckItems.size else TOTAL_CARDS
        binding.tvProgressSubtitle.text = getString(R.string.battery_solitaire_subtitle_format, placedCount, total)
        binding.progressBattery.setProgressCompat(placedCount, true)
        binding.chipStreak.text = getString(R.string.triad_streak_format, comboCount)

        binding.tvV1Count.text = getString(R.string.battery_solitaire_count_format, v1Placed)
        binding.tvV2Count.text = getString(R.string.battery_solitaire_count_format, v2Placed)
        binding.tvV3Count.text = getString(R.string.battery_solitaire_count_format, v3Placed)
    }

    private fun startTimer() {
        timer?.cancel()
        timer = object : CountDownTimer(timeRemainingMs, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                timeRemainingMs = millisUntilFinished
                val minutes = (millisUntilFinished / 1000) / 60
                val seconds = (millisUntilFinished / 1000) % 60
                binding.chipTimer.text = getString(R.string.battery_timer_format, minutes, seconds)
            }

            override fun onFinish() {
                binding.chipTimer.text = getString(R.string.battery_timer_format, 0, 0)
                // Record remaining unplaced cards as needing review
                for (card in allDeckItems) {
                    if (sessionResults.none { it.verb.base.equals(card.verb.base, ignoreCase = true) }) {
                        sessionResults.add(TriadVerbResult(verb = card.verb, isCorrect = false))
                    }
                }
                launchSummaryScreen()
            }
        }.start()
    }

    private fun launchSummaryScreen() {
        val elapsedSec = maxOf(1, ((System.currentTimeMillis() - sessionStartTimeMs) / 1000).toInt())
        val correctCount = sessionResults.count { it.isCorrect }
        val totalCount = allDeckItems.size.coerceAtLeast(1)
        val comboBonus = maxComboCount * 5
        val totalExp = (correctCount * 10) + comboBonus

        QuickTriadSummaryActivity.launch(
            activity = this,
            gameTitle = getString(R.string.reinforcement_title),
            retryClassName = ReinforcementBatteryActivity::class.java.name,
            retryLevel = currentLevel,
            retryErrorMode = isErrorMode,
            exp = totalExp,
            correct = correctCount,
            total = totalCount,
            maxStreak = maxComboCount,
            timeSeconds = elapsedSec,
            comboBonus = comboBonus,
            results = sessionResults
        )
    }

    private fun dpToPx(dp: Float): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    override fun onDestroy() {
        super.onDestroy()
        timer?.cancel()
        timer = null
    }
}
