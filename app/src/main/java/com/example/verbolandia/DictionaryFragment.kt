package com.example.verbolandia

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Rect
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.RecyclerView
import com.example.verbolandia.adapter.VerbAdapter
import com.example.verbolandia.databinding.FragmentDictionaryBinding
import com.example.verbolandia.databinding.LayoutDialogFiltersBinding
import com.example.verbolandia.model.Verb
import com.example.verbolandia.ui.AppBarHelper
import com.example.verbolandia.ui.LeftSlot
import com.example.verbolandia.ui.RightAction
import com.example.verbolandia.ui.SharedViewModel
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

class DictionaryFragment : Fragment() {

    private var _binding: FragmentDictionaryBinding? = null
    private val binding get() = _binding!!

    private val viewModel: SharedViewModel by activityViewModels()
    private lateinit var adapter: VerbAdapter
    private var globalLayoutListener: ViewTreeObserver.OnGlobalLayoutListener? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentDictionaryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        AppBarHelper.configure(
            binding = binding.appBar,
            left = LeftSlot.Logo,
            eyebrow = getString(R.string.app_name),
            title = getString(R.string.nav_dictionary),
            rightActions = listOf(RightAction.Avatar())
        )

        setupRecyclerView()
        setupSearchAndFilterButton()
        setupPaginationControls()
        setupTouchAndScrollDismiss()
        setupKeyboardVisibilityListener()
        setupSwipeGesture()
        observeViewModel()
    }

    override fun onResume() {
        super.onResume()
        viewModel.loadInitialData()
    }

    private fun setupRecyclerView() {
        adapter = VerbAdapter { verb ->
            hideKeyboardAndClearSearchFocus()
            viewModel.onVerbOpened(verb)
            openVerbDetail(verb)
        }
        binding.rvVerbs.adapter = adapter
    }

    private fun setupSearchAndFilterButton() {
        val triggerSearch = View.OnClickListener {
            binding.etSearch.requestFocus()
            val window = activity?.window
            if (window != null) {
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.ime())
            } else {
                val imm = context?.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(binding.etSearch, 0)
            }
        }
        binding.layoutSearchInputArea.setOnClickListener(triggerSearch)
        binding.ivSearchIcon.setOnClickListener(triggerSearch)
        binding.cardSearch.setOnClickListener(triggerSearch)

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s?.toString() ?: ""
                val hasText = query.isNotBlank()
                binding.btnClearSearch.visibility = if (hasText) View.VISIBLE else View.GONE
                updateSearchHighlight(binding.etSearch.hasFocus())
                showSkeletonLoading()
                viewModel.onSearchQueryChanged(query)
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.etSearch.setOnFocusChangeListener { _, hasFocus ->
            updateSearchHighlight(hasFocus)
        }

        binding.etSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH ||
                actionId == EditorInfo.IME_ACTION_DONE ||
                actionId == EditorInfo.IME_ACTION_GO
            ) {
                hideKeyboardAndClearSearchFocus()
                true
            } else {
                false
            }
        }

        binding.btnClearSearch.setOnClickListener {
            binding.etSearch.text?.clear()
            binding.btnClearSearch.visibility = View.GONE
            hideKeyboardAndClearSearchFocus()
        }

        binding.btnOpenFilter.setOnClickListener {
            hideKeyboardAndClearSearchFocus()
            showFilterBottomSheet()
        }

        binding.btnClearFilterPill.setOnClickListener {
            hideKeyboardAndClearSearchFocus()
            showSkeletonLoading()
            viewModel.resetFilters()
        }
    }

    private fun updateSearchHighlight(isActive: Boolean) {
        if (!isAdded) return
        if (isActive) {
            val primaryBlue = MaterialColors.getColor(binding.root, androidx.appcompat.R.attr.colorPrimary)
            val surfaceActive = MaterialColors.getColor(binding.root, com.google.android.material.R.attr.colorSurfaceContainerLowest)
            binding.cardSearch.strokeColor = primaryBlue
            binding.cardSearch.strokeWidth = (2 * resources.displayMetrics.density).toInt()
            binding.cardSearch.setCardBackgroundColor(surfaceActive)
            binding.cardSearch.cardElevation = 3 * resources.displayMetrics.density
            binding.ivSearchIcon.imageTintList = ColorStateList.valueOf(primaryBlue)
        } else {
            val outlineColor = MaterialColors.getColor(binding.root, com.google.android.material.R.attr.colorOutlineVariant)
            val surfaceNormal = MaterialColors.getColor(binding.root, com.google.android.material.R.attr.colorSurfaceContainerLow)
            val mutedIconColor = MaterialColors.getColor(binding.root, com.google.android.material.R.attr.colorOnSurfaceVariant)
            binding.cardSearch.strokeColor = outlineColor
            binding.cardSearch.strokeWidth = (1 * resources.displayMetrics.density).toInt()
            binding.cardSearch.setCardBackgroundColor(surfaceNormal)
            binding.cardSearch.cardElevation = 1 * resources.displayMetrics.density
            binding.ivSearchIcon.imageTintList = ColorStateList.valueOf(mutedIconColor)
        }
    }

    private fun setupPaginationControls() {
        binding.btnPrevPage.setOnClickListener {
            hideKeyboardAndClearSearchFocus()
            showSkeletonLoading()
            viewModel.prevPage()
            scrollToTopList()
        }

        binding.btnNextPage.setOnClickListener {
            hideKeyboardAndClearSearchFocus()
            showSkeletonLoading()
            viewModel.nextPage()
            scrollToTopList()
        }
    }

    private fun hideKeyboardAndClearSearchFocus() {
        if (_binding == null) return
        if (binding.etSearch.hasFocus()) {
            binding.etSearch.clearFocus()
        }
        val imm = context?.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(binding.etSearch.windowToken, 0)
        updateSearchHighlight(false)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupTouchAndScrollDismiss() {
        binding.scrollView.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_DOWN && binding.etSearch.hasFocus()) {
                val outRect = Rect()
                binding.cardSearch.getGlobalVisibleRect(outRect)
                if (!outRect.contains(event.rawX.toInt(), event.rawY.toInt())) {
                    hideKeyboardAndClearSearchFocus()
                }
            }
            false
        }

        binding.rvVerbs.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState != RecyclerView.SCROLL_STATE_IDLE) {
                    hideKeyboardAndClearSearchFocus()
                }
            }
        })

        binding.scrollView.setOnScrollChangeListener { _, _, _, _, _ ->
            if (binding.etSearch.hasFocus()) {
                hideKeyboardAndClearSearchFocus()
            }
        }
    }

    private fun setupKeyboardVisibilityListener() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val isImeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            if (!isImeVisible && _binding != null && binding.etSearch.hasFocus()) {
                hideKeyboardAndClearSearchFocus()
            }
            insets
        }

        globalLayoutListener = ViewTreeObserver.OnGlobalLayoutListener {
            if (_binding == null) return@OnGlobalLayoutListener
            val r = Rect()
            binding.root.getWindowVisibleDisplayFrame(r)
            val screenHeight = binding.root.rootView.height
            val keypadHeight = screenHeight - r.bottom
            val isKeyboardOpen = keypadHeight > screenHeight * 0.15
            if (!isKeyboardOpen && binding.etSearch.hasFocus()) {
                hideKeyboardAndClearSearchFocus()
            }
        }
        binding.root.viewTreeObserver.addOnGlobalLayoutListener(globalLayoutListener)
    }

    private fun setupSwipeGesture() {
        val gestureDetector = GestureDetector(requireContext(), object : GestureDetector.SimpleOnGestureListener() {
            private val SWIPE_THRESHOLD = 80
            private val SWIPE_VELOCITY_THRESHOLD = 80

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (e1 == null) return false
                val diffX = e2.x - e1.x
                val diffY = e2.y - e1.y

                if (abs(diffX) > abs(diffY) &&
                    abs(diffX) > SWIPE_THRESHOLD &&
                    abs(velocityX) > SWIPE_VELOCITY_THRESHOLD
                ) {
                    if (diffX < 0) {
                        // Swipe left -> Next Page
                        if (viewModel.currentPage.value < viewModel.totalPages.value) {
                            showSkeletonLoading()
                            viewModel.nextPage()
                            scrollToTopList()
                            return true
                        }
                    } else {
                        // Swipe right -> Previous Page
                        if (viewModel.currentPage.value > 1) {
                            showSkeletonLoading()
                            viewModel.prevPage()
                            scrollToTopList()
                            return true
                        }
                    }
                }
                return false
            }
        })

        binding.rvVerbs.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                gestureDetector.onTouchEvent(e)
                return false
            }
        })
    }

    private fun showSkeletonLoading() {
        binding.layoutSkeleton.visibility = View.VISIBLE
        binding.rvVerbs.visibility = View.INVISIBLE

        viewLifecycleOwner.lifecycleScope.launch {
            delay(220)
            binding.layoutSkeleton.visibility = View.GONE
            binding.rvVerbs.visibility = View.VISIBLE
            binding.rvVerbs.alpha = 0f
            binding.rvVerbs.animate().alpha(1f).setDuration(150).start()
        }
    }

    private fun scrollToTopList() {
        binding.scrollView.post {
            val targetY = binding.tvSectionHeader.top
            binding.scrollView.smoothScrollTo(0, targetY)
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Paginated verbs
                launch {
                    viewModel.paginatedVerbs.collect { verbs ->
                        adapter.submitList(verbs)
                    }
                }

                // Pagination state & dynamic number pills
                launch {
                    viewModel.currentPage.collect { page ->
                        val totalPages = viewModel.totalPages.value
                        val totalVerbs = viewModel.totalMatchingCount.value

                        binding.btnPrevPage.isEnabled = page > 1
                        binding.btnNextPage.isEnabled = page < totalPages

                        binding.tvSectionResults.text = getString(R.string.page_indicator, page, totalPages)
                        binding.tvPaginationSummary.text = getString(R.string.pagination_summary, page, totalPages, totalVerbs)

                        renderPageNumbers(page, totalPages)
                    }
                }

                launch {
                    viewModel.totalPages.collect { totalPages ->
                        val page = viewModel.currentPage.value
                        val totalVerbs = viewModel.totalMatchingCount.value

                        binding.btnPrevPage.isEnabled = page > 1
                        binding.btnNextPage.isEnabled = page < totalPages

                        binding.tvSectionResults.text = getString(R.string.page_indicator, page, totalPages)
                        binding.tvPaginationSummary.text = getString(R.string.pagination_summary, page, totalPages, totalVerbs)

                        renderPageNumbers(page, totalPages)
                    }
                }

                // Active filter dot & tag pill
                launch {
                    viewModel.isFilterActive.collect { isActive ->
                        binding.viewFilterActiveDot.visibility = if (isActive) View.VISIBLE else View.GONE
                        binding.layoutActiveFilterTag.visibility = if (isActive) View.VISIBLE else View.GONE

                        if (isActive) {
                            val cat = when (viewModel.filterCategory.value) {
                                "IRREGULAR" -> getString(R.string.filter_irregular)
                                "REGULAR" -> getString(R.string.filter_regular)
                                else -> getString(R.string.filter_all)
                            }
                            val lvl = if (viewModel.filterLevel.value == "ALL") "" else " • Nivel ${viewModel.filterLevel.value}"
                            binding.tvActiveFilterDescription.text = getString(R.string.active_filter_desc, cat, lvl)
                        }
                    }
                }

                // Search state header title
                launch {
                    viewModel.isSearching.collect { isSearching ->
                        if (isSearching) {
                            binding.tvSectionHeader.text = getString(R.string.search_results_title)
                        } else {
                            binding.tvSectionHeader.text = getString(R.string.list_header_title)
                        }
                    }
                }

                // Verb of the Day
                launch {
                    viewModel.verbOfTheDay.collect { verbOfToday ->
                        if (verbOfToday != null) {
                            binding.tvVerbOfDayTitle.text = getString(R.string.verbo_del_dia_title_dynamic, verbOfToday.base, verbOfToday.spanishMeaning)
                            binding.tvVerbOfDayV1.text = getString(R.string.verbo_del_dia_v1_dynamic, verbOfToday.base)
                            binding.tvVerbOfDayV2.text = getString(R.string.verbo_del_dia_v2_dynamic, verbOfToday.past)
                            binding.tvVerbOfDayV3.text = getString(R.string.verbo_del_dia_v3_dynamic, verbOfToday.pastParticiple)

                            binding.cardVerbOfDay.setOnClickListener {
                                hideKeyboardAndClearSearchFocus()
                                viewModel.onVerbOpened(verbOfToday)
                                openVerbDetail(verbOfToday)
                            }

                            binding.btnVerbOfDayAudio.setOnClickListener {
                                com.example.verbolandia.util.AudioSpeaker.speak(requireContext(), verbOfToday.base, it)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun renderPageNumbers(currentPage: Int, totalPages: Int) {
        val container = binding.layoutPageNumbersContainer
        container.removeAllViews()

        if (totalPages <= 1) return

        val onPrimaryColor = ContextCompat.getColor(requireContext(), R.color.on_primary)
        val mutedText = ContextCompat.getColor(requireContext(), R.color.on_surface_variant)

        for (i in 1..totalPages) {
            val pageButton = TextView(requireContext()).apply {
                text = "$i"
                textSize = 14f
                textAlignment = View.TEXT_ALIGNMENT_CENTER
                val isCurrent = i == currentPage
                setTextColor(if (isCurrent) onPrimaryColor else mutedText)
                setBackgroundResource(if (isCurrent) R.drawable.bg_page_number_active else R.drawable.bg_page_number_normal)
                setPadding(32, 14, 32, 14)
                val params = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(8, 0, 8, 0)
                }
                layoutParams = params

                setOnClickListener {
                    if (i != viewModel.currentPage.value) {
                        showSkeletonLoading()
                        viewModel.setPage(i)
                        scrollToTopList()
                    }
                }
            }
            container.addView(pageButton)
        }
    }

    private fun showFilterBottomSheet() {
        val dialog = BottomSheetDialog(requireContext())
        val dialogBinding = LayoutDialogFiltersBinding.inflate(layoutInflater)
        dialog.setContentView(dialogBinding.root)

        var selectedCat = viewModel.filterCategory.value
        var selectedLvl = viewModel.filterLevel.value

        val catButtons = mapOf(
            "ALL" to dialogBinding.btnCatAll,
            "IRREGULAR" to dialogBinding.btnCatIrregular,
            "REGULAR" to dialogBinding.btnCatRegular
        )
        val lvlButtons = mapOf(
            "ALL" to dialogBinding.btnLvlAll,
            "A1" to dialogBinding.btnLvlA1,
            "A2" to dialogBinding.btnLvlA2,
            "B1" to dialogBinding.btnLvlB1,
            "B2" to dialogBinding.btnLvlB2,
            "C1" to dialogBinding.btnLvlC1,
            "C2" to dialogBinding.btnLvlC2
        )

        fun refreshGridSelection() {
            styleSwissFilterGroup(catButtons, selectedCat)
            styleSwissFilterGroup(lvlButtons, selectedLvl)
        }

        catButtons.forEach { (key, button) ->
            button.setOnClickListener {
                selectedCat = key
                refreshGridSelection()
            }
        }

        lvlButtons.forEach { (key, button) ->
            button.setOnClickListener {
                selectedLvl = key
                refreshGridSelection()
            }
        }

        refreshGridSelection()

        dialogBinding.btnApplyFilters.setOnClickListener {
            showSkeletonLoading()
            viewModel.applyFilters(selectedCat, selectedLvl)
            dialog.dismiss()
            scrollToTopList()
        }

        dialogBinding.btnResetFilters.setOnClickListener {
            showSkeletonLoading()
            viewModel.resetFilters()
            dialog.dismiss()
            scrollToTopList()
        }

        dialog.show()
    }

    private fun styleSwissFilterGroup(
        buttons: Map<String, com.google.android.material.button.MaterialButton>,
        selectedKey: String
    ) {
        val ctx = requireContext()
        val primaryColor = com.google.android.material.color.MaterialColors.getColor(
            ctx, androidx.appcompat.R.attr.colorPrimary, 0
        )
        val onPrimaryColor = com.google.android.material.color.MaterialColors.getColor(
            ctx, com.google.android.material.R.attr.colorOnPrimary, 0
        )
        val surfaceColor = com.google.android.material.color.MaterialColors.getColor(
            ctx, com.google.android.material.R.attr.colorSurfaceContainerLow, 0
        )
        val onSurfaceColor = com.google.android.material.color.MaterialColors.getColor(
            ctx, com.google.android.material.R.attr.colorOnSurface, 0
        )
        val outlineColor = com.google.android.material.color.MaterialColors.getColor(
            ctx, com.google.android.material.R.attr.colorOutlineVariant, 0
        )
        val strokePx = (1 * resources.displayMetrics.density).toInt()

        buttons.forEach { (key, button) ->
            val isSelected = key.equals(selectedKey, ignoreCase = true)
            if (isSelected) {
                button.backgroundTintList = android.content.res.ColorStateList.valueOf(primaryColor)
                button.setTextColor(onPrimaryColor)
                button.strokeColor = android.content.res.ColorStateList.valueOf(primaryColor)
                button.strokeWidth = 0
            } else {
                button.backgroundTintList = android.content.res.ColorStateList.valueOf(surfaceColor)
                button.setTextColor(onSurfaceColor)
                button.strokeColor = android.content.res.ColorStateList.valueOf(outlineColor)
                button.strokeWidth = strokePx
            }
        }
    }

    private fun showHistoryList(history: List<Verb>) {
        binding.tvSectionHeader.text = getString(R.string.history_title)
        binding.tvSectionResults.text = getString(R.string.history_clear)
        binding.tvSectionResults.setOnClickListener {
            confirmClearHistory()
        }
        adapter.submitList(history)
    }

    private fun confirmClearHistory() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.history_clear_confirm_title)
            .setMessage(R.string.history_clear_confirm_msg)
            .setPositiveButton(R.string.history_clear) { dialog, _ ->
                dialog.dismiss()
                viewModel.clearHistory()
                Snackbar.make(binding.root, R.string.snackbar_history_cleared, Snackbar.LENGTH_SHORT).show()
                viewModel.onSearchQueryChanged(binding.etSearch.text.toString())
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun openVerbDetail(verb: Verb) {
        val intent = Intent(requireContext(), VerbDetailActivity::class.java).apply {
            putExtra(VerbDetailActivity.EXTRA_VERB, verb)
        }
        startActivity(intent)
    }

    private fun CharSequence?.isNull_or_empty(): Boolean = this == null || this.isEmpty()

    fun handleBackPressed(): Boolean {
        if (_binding == null) return false
        val hadFocus = binding.etSearch.hasFocus()
        val hasText = !binding.etSearch.text.isNullOrEmpty()

        if (hadFocus || hasText) {
            if (hasText) {
                binding.etSearch.text?.clear()
            }
            hideKeyboardAndClearSearchFocus()
            return true
        }
        return false
    }

    override fun onDestroyView() {
        globalLayoutListener?.let { listener ->
            binding.root.viewTreeObserver.removeOnGlobalLayoutListener(listener)
        }
        globalLayoutListener = null
        super.onDestroyView()
        _binding = null
    }
}
