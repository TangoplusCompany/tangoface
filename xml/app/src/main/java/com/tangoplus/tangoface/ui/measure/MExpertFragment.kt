package com.tangoplus.tangoface.ui.measure

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.tangoplus.tangoface.R
import com.tangoplus.tangoface.data.db.FaceDao
import com.tangoplus.tangoface.data.db.FaceDatabase
import com.tangoplus.tangoface.data.db.FaceStatic.Companion.getCurrentDateTime
import com.tangoplus.tangoface.databinding.FragmentMExpertBinding
import com.tangoplus.tangoface.domain.util.AnimationUtility.animateGuideToCorner
import com.tangoplus.tangoface.domain.util.AnimationUtility.cancelGuideAnimation
import com.tangoplus.tangoface.domain.util.AnimationUtility.fadeDim
import com.tangoplus.tangoface.domain.util.ClassifyUtility.calculateHorizontalRatio
import com.tangoplus.tangoface.domain.util.FileUtility.setOnSingleClickListener
import com.tangoplus.tangoface.domain.util.FileUtility.toFaceStatic
import com.tangoplus.tangoface.domain.util.FileUtility.toJsonString
import com.tangoplus.tangoface.domain.util.LandmarkUtility.calculateScreenX
import com.tangoplus.tangoface.domain.util.LandmarkUtility.calculateScreenY
import com.tangoplus.tangoface.domain.util.MeasureUtility.createGuideTextAnimation
import com.tangoplus.tangoface.domain.util.MeasureUtility.getGuideText
import com.tangoplus.tangoface.domain.util.MeasureUtility.showPreviousDialog
import com.tangoplus.tangoface.domain.util.PreferenceUtility
import com.tangoplus.tangoface.domain.util.UXUtility.playSound
import com.tangoplus.tangoface.domain.util.UXUtility.startLongVibrate
import com.tangoplus.tangoface.domain.vo.Sequence
import com.tangoplus.tangoface.ui.main.MainActivity
import com.tangoplus.tangoface.ui.main.vm.MainViewModel
import com.tangoplus.tangoface.ui.measure.vm.InputViewModel
import com.tangoplus.tangoface.ui.measure.vm.MeasureViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.getValue
import kotlin.math.roundToInt

class MExpertFragment : Fragment() {
  private lateinit var bd : FragmentMExpertBinding
  private val mvm : MeasureViewModel by activityViewModels()
  private val viewModel: MainViewModel by activityViewModels()
  private val ivm : InputViewModel by activityViewModels()
  private var timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
  private lateinit var fDao: FaceDao
  private lateinit var prefsUtil: PreferenceUtility
  private var isCountDown = false
  private var isJawOpeningSave = false

  private val mCountDown: CountDownTimer by lazy {
    object : CountDownTimer(3000, 1000) {
      @SuppressLint("SetTextI18n")
      override fun onTick(millisUntilFinished: Long) {
        requireActivity().runOnUiThread {
          bd.clMECountDown.visibility = View.VISIBLE
          bd.clMECountDown.alpha = 1f
          bd.tvMECountDown.text = "${(millisUntilFinished / 1000.0f).roundToInt()}"
          Log.v("count", "${bd.tvMECountDown.text}")
          if (millisUntilFinished > 500f) {
            playSound(R.raw.camera_countdown)
          }
        }
      }

      override fun onFinish() {
        Log.v("카운트 끝", "${mvm.face2DResult}, 현재 seq: ${mvm.currentSeq}")
        if (mvm.face2DResult?.landmarks?.isNotEmpty() == true) {
          timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
          hideViews()
          playSound(R.raw.camera_shutter)
          viewModel.startSequence()
          lifecycleScope.launch {
            viewModel.setContourSave(true)

            when (mvm.currentSeq) {
              Sequence.JAW_LEFT_TILT, Sequence.JAW_RIGHT_TILT -> {
                setJawTiltRecordingGuideText(mvm.currentSeq)
                mvm.startVideoRecording(requireActivity()) {
                  cancelJawTiltGuideText()
//                  mvm.resultBundleToJson(mvm.currentSeq)
                  Log.v("동적 저장완료", "jawOpening: ${isJawOpeningSave},bitmap: ${mvm.maxJawOpeningBitmap}")
                  if (mvm.currentSeq == Sequence.JAW_RIGHT_TILT &&  !isJawOpeningSave && mvm.maxJawOpeningBitmap != null) {
                    requireActivity().lifecycleScope.launch {
//                      saveDebugBitmap(requireContext(), mvm.maxJawOpeningBitmap!!, "JAWOPENING")
                      mvm.processAndSaveFrameData(
                        Sequence.JAW_OPENING,
                        requireActivity(),
                        mvm.maxJawOpeningBitmap!!,
                        depthData = mvm.maxJawOpeningDepthData,
                        depthW = mvm.maxJawOpeningDepthW,
                        depthH = mvm.maxJawOpeningDepthH,
                        face2D = mvm.maxJawOpeningFace2D
                      )
                      mvm.resultBundleToJson(Sequence.JAW_OPENING, mvm.maxJawOpeningFace2D, mvm.maxJawOpening3D)
                    }
                    isJawOpeningSave = true
                  }
                  updateUI()
                }
              }

              else -> {
                mvm.startScan()
                bd.vMELoading.fadeDim(show = true, targetAlpha = 1f)
                playSound(R.raw.camera_shutter)
                lifecycleScope.launch {
                  viewModel.setContourSave(true) // 컨투어를 위한 shortArray 추출 및 저장
                  val success = mvm.captureImage(mvm.currentSeq, requireActivity())  // 여기서 saveMediaStorage까지 전부 완료
                  if (success) {
                    // hairline, pose 전부 끝난 시점
                    mvm.resultBundleToJson(mvm.currentSeq)
                    if (mvm.currentHairLine2DCoordinate.size == 7) {
                      val absoluteLandmarkPairs = mvm.face2DResult?.landmarks?.map {
                        Pair(calculateScreenX( it.x), calculateScreenY( it.y))
                      }?.toMutableList()
                      // 🕊️🕊️🕊️🕊️ 여기서 vertical 비율 넣기
                      absoluteLandmarkPairs?.let { pairs ->
                        val horizontalRatio = calculateHorizontalRatio(pairs, mvm.currentHairLine2DCoordinate)
                        val comfortJo = mvm.staticMap.getOrPut(Sequence.COMFORT) { JSONObject() }
                        comfortJo.put("horizontal_ratio", horizontalRatio)
                      }
                    }
                    mvm.currentHairLine3DCoordinate.clear()
                    startLongVibrate(requireContext())
                    // 이 블록 안의 코드는 애니메이션이 왕복을 마치고 완전히 멈췄을 때 실행됩니다.
                    viewModel.finishSequence()
                    updateUI()
                  } else {
                    bd.vMELoading.fadeDim(show = false)
                    mvm.stopScan()
                    viewModel.setCountDownFlag(false)
                    viewModel.finishSequence()
                    bd.btnMEShooting.isEnabled = true
                    bd.tvMEPrevious.isEnabled = true
                    isCountDown = false
                    Toast.makeText(requireContext(), "촬영에 실패했습니다. 다시 시도해주세요", Toast.LENGTH_SHORT).show()
                  }
                }
              }
            }
          }
        } else {
          Toast.makeText(requireContext(), "얼굴 인식에 문제가 발생했습니다. 다시 시도해주세요", Toast.LENGTH_SHORT).show()
          bd.clMECountDown.visibility = View.GONE
          mCountDown.cancel()
          mvm.stopScan()
          viewModel.setCountDownFlag(false)
          bd.btnMEShooting.isEnabled = true
          bd.tvMEPrevious.isEnabled = true
          isCountDown = false
        }
      }
    }
  } //  ------! 카운트 다운 끝 !-------


  override fun onCreateView(
    inflater: LayoutInflater, container: ViewGroup?,
    savedInstanceState: Bundle?
  ): View {
    bd = FragmentMExpertBinding.inflate(inflater)
    return bd.root
  }

  override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
    super.onViewCreated(view, savedInstanceState)

    prefsUtil = PreferenceUtility(requireActivity())
    preloadGuides()
    ivm.isFinishInput.observe(viewLifecycleOwner) { isFinished ->
      if (isFinished && ivm.consumeGuideEvent()) {
        viewLifecycleOwner.lifecycleScope.launch {
          delay(50L)
          if (!isAdded) return@launch
          showSequenceGuide(mvm.currentSeq)
        }
      }
    }

    bd.btnMEShooting.setOnSingleClickListener {
      if (bd.btnMEShooting.text == "결과보기") {

        bd.btnMEShooting.isEnabled = false

        if (ivm.birthdayValue.value == "날짜 선택") {
          ivm.birthdayValue.value = ""
        }

        lifecycleScope.launch(Dispatchers.IO) {
          // 💡 [단계 2] 코루틴 내부 전체를 try-finally로 감쌉니다.
          try {
            val fd = FaceDatabase.getDatabase(requireActivity())
            fDao = fd.faceDao()

            Log.v("userSn설정잘됐는지", "is init? = ${mvm.currentUserSn}, ${mvm.allSeqs}")
            val allSeqs = mvm.allSeqs
            val staticJos = mutableListOf<JSONObject>()
            val usedSeqs = mutableListOf<Sequence>()   // staticJos와 같은 순서로 쌓을 시퀀스

            allSeqs.forEach { sequence ->
              val raw = mvm.staticMap[sequence] ?: return@forEach
              staticJos.add(mvm.setJo(raw, sequence, ivm, prefsUtil, true))
              usedSeqs.add(sequence)
            }

            val now = getCurrentDateTime()
            val transStatics = staticJos.map {
              it.toFaceStatic().copy(
                user_sn = mvm.currentUserSn,
                reg_date = now
              )
            }

            for (static in transStatics) {
              fDao.insertStatic(static)
            }

            val mergedJOBeforeFileName = mutableListOf<JSONObject>()
            for (i in 0 until staticJos.size) {
              val sequence = usedSeqs[i]
              val mergedJSON = JSONObject().apply {
                put("data", JSONObject(transStatics[i].toJsonString()))
                put("face_landmark", mvm.coordinatesMap[sequence])
                put("pose_landmark", mvm.plrMap[sequence])

                if (sequence == Sequence.COMFORT) {
                  put("hairline_landmark", mvm.hairLineMap[sequence])
                }
              }
              mergedJOBeforeFileName.add(mergedJSON)

              val fileName = mvm.mediaFileNameMap[sequence] ?: continue
              Log.v("저장매핑", "seq=$sequence, file=$fileName, " +
                "occ=${mergedJSON.optJSONObject("data")?.optDouble("occlusal_eye_horizontal_angle")}, " +
                "left=${mergedJSON.optJSONObject("data")?.optDouble("jaw_left_tilt_left_mandibular_distance")}")


              val jsonPath = mvm.saveJsonToStorage(
                requireActivity(),
                mergedJSON,
                fileName.replace(".webp", "").replace(".mp4", "")
              )

              mergedJSON.put("json_file_name", jsonPath)
              mvm.mergedJA.put(mergedJSON)
            }

            // 정상적으로 모든 헤비 연산이 끝난 시점
            withContext(Dispatchers.Main) {
              val lastTempServerSn = prefsUtil.getLastTempServerSn()
              prefsUtil.setNextTempServerSn()

              val intent = Intent(requireActivity(), MainActivity::class.java)
              intent.putExtra("serverSn", lastTempServerSn)
              startActivity(intent)
              requireActivity().finishAffinity()
            }

          } catch (e: Exception) {
            // 💡 연산 도중 에러(DB 풀, 용량 부족 등)가 났을 때 로그를 남깁니다.
            Log.e("ShootingClick", "❌ 데이터 처리 중 예외 발생: ${e.message}")
            e.printStackTrace()
          } finally {
            // 💡 [단계 3] 어떤 이유로든 작업이 종료되면 버튼 잠금을 해제합니다.
            // 성공 시엔 finishAffinity()로 죽지만, 실패 시 사용자가 재시도할 수 있어야 하므로 필수입니다.
            withContext(Dispatchers.Main) {
              bd.btnMEShooting.isEnabled = true
            }
          }
        }
      } else {
        if (!isCountDown) {
          startTimer()
        }
      }
    }

    bd.tvMEPrevious.setOnSingleClickListener {
      showPreviousDialog(requireActivity(), { setPreviousStep() })
    }
    bd.tvMEGuide.setOnSingleClickListener {
      val dialog  = JawGuideDialogFragment()
      dialog.show(requireActivity().supportFragmentManager, "")
//      val gyro = GyroDialogFragment()
//      gyro.show(requireActivity().supportFragmentManager, "")
    }
  }

  private fun hideViews() {
    bd.clMECountDown.visibility = View.INVISIBLE
  }

  private fun setPreviousStep() {
    if (mvm.currentSeq != Sequence.JAW_RIGHT_TILT) mvm.moveToPreviousSeq()

    Log.v("이전seq", "${mvm.progressSeqs}/${mvm.currentSeq} : ${mvm.allSeqs}")
    bd.clMECountDown.visibility = View.GONE
    mCountDown.cancel()
    showSequenceGuide(mvm.currentSeq)

    bd.btnMEShooting.apply {
      text = ""
      width = 150
      height = 150
      background = ContextCompat.getDrawable(context, R.drawable.btn_camera)
      isEnabled = true
    }
    bd.tvMEPrevious.apply {
      visibility = if (mvm.currentSeq == mvm.allSeqs[0]) View.INVISIBLE else View.VISIBLE
      isEnabled = true
    }

    viewModel.setCountDownFlag(false)

    val ci =  mvm.getSeqIndex()
    val seqsToRemove = when (mvm.currentSeq) {
      Sequence.JAW_LEFT_TILT -> listOf(
        Sequence.JAW_LEFT_TILT, Sequence.OCCLUSAL, Sequence.JAW_OPENING
      )
      else -> listOf(mvm.currentSeq)
    }

    if (mvm.currentSeq == Sequence.JAW_LEFT_TILT) {
      mvm.isOcclusalSaved = false
    }

    seqsToRemove.forEach { seq ->
      mvm.staticMap.remove(seq)
      mvm.coordinatesMap.remove(seq)
      mvm.plrMap.remove(seq)
      mvm.hairLineMap.remove(seq)
      mvm.mediaFileNameMap.remove(seq)
    }

    Log.v("STATIC삭제", "삭제=$seqsToRemove, 남은키=${mvm.staticMap.keys}")
    isCountDown = false

  }

  private fun setGuideAnimation(seq: Sequence, isEnded: Boolean) {
    cancelJawTiltGuideText()
    if (!isEnded && (seq == Sequence.JAW_LEFT_TILT || seq == Sequence.JAW_RIGHT_TILT)) {
      setJawTiltGuideText(seq)
      return
    }
    bd.tvMESeqGuide.apply {
      clearAnimation()
      text = if (isEnded) {
        "수고하셨습니다\n버튼을 눌러 결과를 확인해보세요"
      } else {
        getGuideText(seq, isExpert = true)
      }
      visibility = View.VISIBLE
      startAnimation(createGuideTextAnimation())
    }
  }

  private fun showSequenceGuide(seq: Sequence, onGuideVisible: (() -> Unit)? = null) {
    val (res, time) = mvm.guideMaps.getOrDefault(seq, Pair(R.drawable.guide_resting, 3000L))
    bd.cvMEFrame.visibility = View.VISIBLE
    bd.ivMEFrame.apply {
      visibility = View.VISIBLE
      alpha = 1f
      scaleX = if (seq == Sequence.JAW_RIGHT_TILT) -1f else 1f
    }
    setGlideIv(res)
    bd.tvMESeq.apply {
      text = seq.displayName
      visibility = View.VISIBLE
      alpha = 1.0f
    }
    setGuideAnimation(seq, false)
    bd.clMESeqGuide.animateGuideToCorner(bd.clME, 1.5f, time, onGuideVisible = onGuideVisible)
  }

  private val guideHandler = Handler(Looper.getMainLooper())
  private val guideRunnables = mutableListOf<Runnable>()

  // ------! 타이머 control 시작 !------
  private fun startTimer() {
    // 시작 버튼 후 시작
    isCountDown = true
    bd.clMESeqGuide.cancelGuideAnimation(snapToCorner = true)
    bd.btnMEShooting.isEnabled = false
    bd.tvMEPrevious.isEnabled = false
    Log.v("startTimer", "${mvm.currentSeq} / ${mvm.allSeqs.size}")
    mCountDown.start()
    viewModel.setCountDownFlag(true)
    // ------! 타이머 control 끝 !------
  }

  private fun updateUI() {

    mvm.stopScan()
    val isProcessing = mvm.moveToNextSeq()
    if (!isProcessing) {
      bd.vMELoading.fadeDim(show = false)
      bd.clMESeqGuide.cancelGuideAnimation(snapToCorner = true)
      Glide.with(this).clear(bd.ivMEFrame)
      bd.cvMEFrame.visibility = View.GONE
      setGuideAnimation(mvm.currentSeq, true)
      bd.clMECountDown.visibility = View.GONE
      bd.btnMEShooting.apply {
        text = "결과보기"
        isEnabled = true
        width = 200
        height = 120
        background = ContextCompat.getDrawable(context, R.drawable.color_gradation_accent_64)
      }

      mCountDown.cancel()
      Log.v("몇단계?", "Max repeats reached, stopping the loop")
    } else {

      viewModel.setCountDownFlag(false)
      showSequenceGuide(mvm.currentSeq) {
        bd.vMELoading.fadeDim(show = false)
      }

      bd.btnMEShooting.apply {
        text = ""
        width = 150
        height = 150
        background = ContextCompat.getDrawable(context, R.drawable.btn_camera)
      }
    }

    bd.btnMEShooting.apply {
      isEnabled = true
    }
    bd.tvMEPrevious.apply {
      visibility = View.VISIBLE
      isEnabled = true
    }
    Handler(Looper.getMainLooper()).postDelayed({
      viewModel.finishSequence()
    }, 1500)
    isCountDown = false
  }


  private fun setJawTiltGuideText(step: Sequence) {
    val guideText = getGuideText(step, isExpert = true)
    showSequentialGuideText(guideText, 3500L)
  }

  private fun setJawTiltRecordingGuideText(step: Sequence) {
    val guideText = when (step) {
      Sequence.JAW_LEFT_TILT -> "천천히 턱을 왼쪽으로 당겨주세요|입을 최대한 열어주세요|입을 앙 다물면 측정이 종료됩니다"
      Sequence.JAW_RIGHT_TILT -> "천천히 턱을 오른쪽으로 당겨주세요|입을 최대한 열어주세요|입을 앙 다물면 측정이 종료됩니다"
      else -> return
    }
    showSequentialGuideText(guideText, 2000L, animate = false)
  }

  private fun showSequentialGuideText(guideText: String, delayMs: Long, animate: Boolean = true) {
    if (guideText.isEmpty()) return

    cancelJawTiltGuideText()
    val lines = guideText.split("|").map { it.trim() }.filter { it.isNotEmpty() }
    var accumulatedDelay = 0L

    lines.forEach { line ->
      val runnable = Runnable {
        if (!isAdded) return@Runnable
        bd.tvMESeqGuide.apply {
          clearAnimation()
          text = line
          visibility = View.VISIBLE
          if (animate) {
            startAnimation(createGuideTextAnimation())
          }
        }
      }

      guideRunnables.add(runnable)
      guideHandler.postDelayed(runnable, accumulatedDelay)
      accumulatedDelay += delayMs
    }
  }
  fun cancelJawTiltGuideText() {
    guideRunnables.forEach { runnable -> guideHandler.removeCallbacks(runnable) }
    guideRunnables.clear()
  }

  override fun onDestroyView() {
    mCountDown.cancel()
    cancelJawTiltGuideText()
    bd.clMESeqGuide.cancelGuideAnimation(snapToCorner = false)
    super.onDestroyView()
  }

  fun setGlideIv(rscDrawable: Int) {
    Glide.with(this)
      .asGif()
      .load(rscDrawable)
      .into(bd.ivMEFrame)
  }

  private fun preloadGuides() {
    val heavyResIds = listOf(
      R.drawable.guide_resting,
      R.drawable.guide_jaw_tilt,
      R.drawable.guide_neck_extention
    )
    heavyResIds.forEach { resId ->
      Glide.with(this)
        .load(resId)
        .diskCacheStrategy(DiskCacheStrategy.ALL)
        .preload()
    }
  }
}