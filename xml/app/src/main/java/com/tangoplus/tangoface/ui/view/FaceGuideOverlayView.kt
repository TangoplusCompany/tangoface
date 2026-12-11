package com.tangoplus.tangoface.ui.view

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import kotlin.math.hypot

class FaceGuideOverlayView @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
	defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

	enum class GuideState {
		OUT_OF_BOUNDS, // 영역 이탈 / 대기 (흰색)
		ALIGNED,       // 원 내부 정렬 및 적정 크기 충족 (초록색)
		TOO_CLOSE      // 원보다 얼굴이 너무 큼 (주황/빨간색)
	}

	// 현재 상태 플래그 (외부에서 읽기/설정 가능)
	var currentState: GuideState = GuideState.OUT_OF_BOUNDS
		set(value) {
			if (field != value) {
				field = value
				updateBorderColor()
				invalidate()
			}
		}

	// 원 위치 및 크기 비율 (화면 너비/높이 기준)
	var centerYRatio: Float = 0.30f      // 위에서 30% 위치
	var radiusWidthRatio: Float = 0.28f  // 화면 너비 대비 반지름 비율 (태블릿 가로/세로에 따라 조절)

	private var circleCenterX = 0f
	private var circleCenterY = 0f
	private var circleRadius = 0f

	private val maskPath = Path().apply {
		fillType = Path.FillType.EVEN_ODD
	}

	// 주변 어두운 반투명 영역 (알파 약 60%)
	private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		color = Color.parseColor("#99000000")
		style = Paint.Style.FILL
	}

	// 원 테두리 선
	private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		color = Color.WHITE
		style = Paint.Style.STROKE
		strokeWidth = 8f
	}

	override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
		super.onSizeChanged(w, h, oldw, oldh)
		circleCenterX = w * 0.5f
		circleCenterY = h * centerYRatio
		circleRadius = minOf(w, h) * radiusWidthRatio

		maskPath.reset()
		maskPath.addRect(0f, 0f, w.toFloat(), h.toFloat(), Path.Direction.CW)
		maskPath.addCircle(circleCenterX, circleCenterY, circleRadius, Path.Direction.CW)
	}

	override fun onDraw(canvas: Canvas) {
		super.onDraw(canvas)
		canvas.drawPath(maskPath, maskPaint)
		canvas.drawCircle(circleCenterX, circleCenterY, circleRadius, borderPaint)
	}

	private fun updateBorderColor() {
		borderPaint.color = when (currentState) {
			GuideState.OUT_OF_BOUNDS -> Color.WHITE
			GuideState.ALIGNED -> Color.parseColor("#00E676") // 초록색
			GuideState.TOO_CLOSE -> Color.parseColor("#FF5252") // 빨간색
		}
	}

	/**
	 * 이미 뷰 좌표계로 변환된 십자선 4개 꼭짓점(이마, 턱, 좌/우 귀)을 받아
	 * 원 내부 포함 여부를 계산하고 상태를 갱신합니다.
	 *
	 * @param marginRatio 원 테두리 안쪽 여유 비율 (0.95f = 반지름의 95% 안에 들어와야 통과)
	 * @param minSizeRatio 원 지름 대비 최소 얼굴 크기 비율 (너무 멀리 서는 것 방지)
	 */
	fun evaluateFaceFit(
		forehead: PointF,
		chin: PointF,
		leftEar: PointF,
		rightEar: PointF,
		marginRatio: Float = 0.95f,
		minSizeRatio: Float = 0.55f
	): GuideState {
		if (circleRadius <= 0f) return currentState

		val points = listOf(forehead, chin, leftEar, rightEar)
		val allowedRadius = circleRadius * marginRatio

		// 1. 4개 기준점이 모두 원 안쪽에 들어오는지 확인
		val allInside = points.all { pt ->
			hypot(pt.x - circleCenterX, pt.y - circleCenterY) <= allowedRadius
		}

		// 2. 얼굴 세로 길이(이마~턱)가 원 지름 대비 너무 작거나 크지 않은지 확인
		val faceHeight = hypot(forehead.x - chin.x, forehead.y - chin.y)
		val diameter = circleRadius * 2f

		val nextState = when {
			faceHeight > diameter * marginRatio -> GuideState.TOO_CLOSE
			allInside && faceHeight >= diameter * minSizeRatio -> GuideState.ALIGNED
			else -> GuideState.OUT_OF_BOUNDS
		}

		currentState = nextState
		return nextState
	}

	/**
	 * FaceLandmarker의 NormalizedLandmark(0.0~1.0)를 바로 넘길 때 사용
	 */
	fun evaluateNormalizedLandmarks(
		foreheadNorm: PointF,
		chinNorm: PointF,
		leftEarNorm: PointF,
		rightEarNorm: PointF,
		isMirrored: Boolean = true
	): GuideState {
		fun toViewPoint(norm: PointF): PointF {
			val nx = if (isMirrored) 1f - norm.x else norm.x
			return PointF(nx * width, norm.y * height)
		}
		return evaluateFaceFit(
			toViewPoint(foreheadNorm),
			toViewPoint(chinNorm),
			toViewPoint(leftEarNorm),
			toViewPoint(rightEarNorm)
		)
	}
}