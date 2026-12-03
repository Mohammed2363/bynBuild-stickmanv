package com.gokux.stickwarrior

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import kotlin.math.sin
import kotlin.random.Random

enum class FighterState { IDLE, WALK, ATTACK, HURT, DEAD, CHARGING, BLOCKING }

enum class AuraTier(val label: String, val color: Int, val damageMultiplier: Float) {
    NONE("", Color.WHITE, 1f),
    IGNITION("IGNITION", Color.parseColor("#2979FF"), 1.15f),
    OVERDRIVE("OVERDRIVE", Color.parseColor("#FF6D00"), 1.35f),
    ASCENDANT("ASCENDANT", Color.parseColor("#FFD700"), 1.6f)
}

enum class WeaponType { FISTS, SWORD, PLASMA_CANNON, ENERGY_BLADE, SCYTHE }
enum class EnemyType { GRUNT, RANGED, SHIELD, DASHER, DRONE, BOSS, ELITE }

data class ArenaTheme(
    val skyTop: Int, val skyBottom: Int, val groundFill: Int, val lineGlow: Int, val skylineColor: Int, val name: String
)

object ArenaThemes {
    val themes = listOf(
        ArenaTheme(Color.parseColor("#0B0B12"), Color.parseColor("#1A0E16"), Color.parseColor("#2A0A12"), Color.parseColor("#FF1744"), Color.parseColor("#3A1020"), "NEON ALLEY"),
        ArenaTheme(Color.parseColor("#05121A"), Color.parseColor("#071826"), Color.parseColor("#0A1C2A"), Color.parseColor("#00E5FF"), Color.parseColor("#0E2636"), "CYBER DOJO"),
        ArenaTheme(Color.parseColor("#1A0A05"), Color.parseColor("#2A1206"), Color.parseColor("#331505"), Color.parseColor("#FF6D00"), Color.parseColor("#3A1E0A"), "INFERNO PIT"),
        ArenaTheme(Color.parseColor("#0A0515"), Color.parseColor("#160A2A"), Color.parseColor("#1C0E33"), Color.parseColor("#AB47BC"), Color.parseColor("#241038"), "VOID RUINS"),
        ArenaTheme(Color.parseColor("#001010"), Color.parseColor("#002020"), Color.parseColor("#013030"), Color.parseColor("#39FF88"), Color.parseColor("#013838"), "TOXIC ZONE"),
        ArenaTheme(Color.parseColor("#120A00"), Color.parseColor("#241400"), Color.parseColor("#301A00"), Color.parseColor("#FFD700"), Color.parseColor("#3A2400"), "ASCENDANT REALM")
    )
    fun forLevel(level: Int): ArenaTheme {
        val index = ((level - 1) / 10).coerceIn(0, themes.size - 1)
        return themes[index]
    }
}

class Particle(var x: Float, var y: Float, val color: Int, val isSpark: Boolean = false) {
    private var vx = Random.nextFloat() * 8f - 4f
    private var vy = if (isSpark) Random.nextFloat() * -4f - 2f else Random.nextFloat() * -6f - 1f
    var life = 1f
        private set
    private val size = Random.nextFloat() * 5f + 2f
    private val angle = Random.nextFloat() * 360f
    private val length = Random.nextFloat() * 22f + 14f

    fun update() {
        x += vx
        y += vy
        vy += if (isSpark) 0.1f else 0.25f
        life -= if (isSpark) 0.08f else 0.03f
    }

    fun isDead() = life <= 0f

    fun draw(canvas: Canvas, paint: Paint) {
        paint.clearShadowLayer()
        paint.alpha = (life.coerceIn(0f, 1f) * 255).toInt()
        if (isSpark) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = color
            paint.setShadowLayer(10f, 0f, 0f, color)
            val rad = Math.toRadians(angle.toDouble())
            val dx = (kotlin.math.cos(rad) * length * life).toFloat()
            val dy = (kotlin.math.sin(rad) * length * life).toFloat()
            canvas.drawLine(x, y, x + dx, y + dy, paint)
            paint.clearShadowLayer()
        } else {
            paint.style = Paint.Style.FILL
            paint.color = color
            canvas.drawCircle(x, y, size, paint)
        }
        paint.alpha = 255
    }
}

// TrailSnapshot: بيحتفظ بمعلومات كاملة عن اللاعب عشان نعمل Afterimage
class TrailSnapshot(
    val x: Float, val y: Float, val facingRight: Boolean, var alpha: Float, val color: Int,
    val state: FighterState, val weapon: WeaponType
)

class FloatingReward(var x: Float, var y: Float, val targetX: Float, val targetY: Float, val isGem: Boolean) {
    var life = 40
    var alive = true
    fun update() {
        x += (targetX - x) * 0.18f
        y += (targetY - y) * 0.18f
        life--
        if (life <= 0) alive = false
    }
}

class Projectile(var x: Float, val y: Float, val vx: Float, val damage: Float, val fromPlayer: Boolean, val isBeam: Boolean = false) {
    var alive = true
    val radius = if (isBeam) 16f else 8f
    fun update() { x += vx }
}

open class Fighter(var x: Float, val groundY: Float) {
    var y: Float = groundY
    var vx = 0f
    var vy = 0f
    var facingRight = true
    var state = FighterState.IDLE
    var maxHealth = 100f
    var health = 100f
    var attackCooldown = 0
    var attackTimer = 0
    var hurtTimer = 0
    var animTime = 0f
    var onGround = true
    var scaleY = 1f
    var noGravity = false
    var knockbackVx = 0f
    var hitFlashTimer = 0 // تأثير وميض الضرب

    val isAlive get() = health > 0f

    fun updateKnockback() {
        if (knockbackVx != 0f) {
            x += knockbackVx
            knockbackVx *= 0.85f
            if (kotlin.math.abs(knockbackVx) < 0.15f) knockbackVx = 0f
        }
    }

    fun takeDamage(amount: Float): Float {
        if (!isAlive) return 0f
        val applied = amount
        health -= applied
        if (health < 0f) health = 0f
        hurtTimer = 10
        hitFlashTimer = 6 // تفعيل الوميض
        state = if (health <= 0f) FighterState.DEAD else FighterState.HURT
        return applied
    }

    fun applyGravity(groundLevel: Float) {
        if (noGravity) return
        vy += 0.9f
        y += vy
        if (y >= groundLevel) {
            if (vy > 8f) scaleY = 0.78f
            y = groundLevel
            vy = 0f
            onGround = true
        } else {
            onGround = false
        }
    }

    fun updateSquash() {
        scaleY += (1f - scaleY) * 0.25f
        if (hitFlashTimer > 0) hitFlashTimer--
    }

    fun drawStickman(
        canvas: Canvas,
        paint: Paint,
        bodyColor: Int,
        auraColor: Int,
        scale: Float,
        weapon: WeaponType = WeaponType.FISTS,
        alphaOverride: Int = 255
    ) {
        val finalBodyColor = if (hitFlashTimer > 0) Color.WHITE else bodyColor
        
        val dir = if (facingRight) 1f else -1f
        val headR = 16f * scale
        val bodyLen = 46f * scale * scaleY
        val legLen = 40f * scale
        val lean = if (state == FighterState.WALK) dir * 6f * scale else 0f

        val hipY = y - legLen
        val neckY = hipY - bodyLen
        val headCy = neckY - headR

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 6f * scale
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = finalBodyColor
        paint.alpha = alphaOverride
        
        // توهج ناعم باستخدام Xfermode لو الهالة شغالة
        if (auraColor != Color.TRANSPARENT && alphaOverride == 255) {
            paint.setShadowLayer(26f * scale, 0f, 0f, auraColor)
        } else {
            paint.clearShadowLayer()
        }

        canvas.drawCircle(x + lean, headCy, headR, paint)
        canvas.drawLine(x + lean, neckY, x, hipY, paint)

        val walkSwing = if (state == FighterState.WALK) sin(animTime * 12f) * 20f * scale else 0f
        canvas.drawLine(x, hipY, x - 12f * scale - walkSwing, hipY + legLen, paint)
        canvas.drawLine(x, hipY, x + 12f * scale + walkSwing, hipY + legLen, paint)

        if (state == FighterState.ATTACK) {
            val punchExtend = (1f - (attackTimer / 10f)).coerceIn(0f, 1f)
            canvas.drawLine(x, neckY + 8f * scale, x + dir * (34f * scale + 24f * scale * punchExtend), neckY + 4f * scale, paint)
            canvas.drawLine(x, neckY + 8f * scale, x - dir * 10f * scale, neckY + 20f * scale, paint)
        } else if (state == FighterState.BLOCKING) {
            canvas.drawLine(x, neckY + 8f * scale, x + dir * 22f * scale, neckY - 6f * scale, paint)
            canvas.drawLine(x, neckY + 8f * scale, x - dir * 10f * scale, neckY + 20f * scale, paint)
        } else {
            val armSwing = if (state == FighterState.WALK) sin(animTime * 12f + Math.PI.toFloat()) * 16f * scale else 0f
            canvas.drawLine(x + lean, neckY + 8f * scale, x + lean - 14f * scale - armSwing, neckY + 26f * scale, paint)
            canvas.drawLine(x + lean, neckY + 8f * scale, x + lean + 14f * scale + armSwing, neckY + 26f * scale, paint)
        }

        // رسم الأسلحة
        when (weapon) {
            WeaponType.SWORD -> {
                paint.strokeWidth = 4f * scale
                canvas.drawLine(x + dir * 20f * scale, neckY + 10f * scale, x + dir * 54f * scale, neckY - 18f * scale, paint)
            }
            WeaponType.PLASMA_CANNON -> {
                paint.strokeWidth = 7f * scale
                paint.color = Color.parseColor("#00E5FF")
                paint.setShadowLayer(16f * scale, 0f, 0f, paint.color)
                canvas.drawLine(x + dir * 18f * scale, neckY + 12f * scale, x + dir * 46f * scale, neckY + 12f * scale, paint)
            }
            WeaponType.ENERGY_BLADE -> {
                paint.strokeWidth = 5f * scale
                paint.color = Color.parseColor("#FF1744")
                paint.setShadowLayer(22f * scale, 0f, 0f, paint.color)
                canvas.drawLine(x + dir * 20f * scale, neckY + 10f * scale, x + dir * 64f * scale, neckY - 26f * scale, paint)
            }
            WeaponType.SCYTHE -> {
                paint.strokeWidth = 5f * scale
                paint.color = Color.parseColor("#AB47BC")
                paint.setShadowLayer(20f * scale, 0f, 0f, paint.color)
                canvas.drawLine(x + dir * 20f * scale, neckY + 10f * scale, x + dir * 70f * scale, neckY + 10f * scale, paint)
                canvas.drawArc(x + dir * 60f * scale, neckY - 20f * scale, x + dir * 90f * scale, neckY + 40f * scale, 90f, 180f, false, paint)
            }
            WeaponType.FISTS -> {}
        }
        paint.clearShadowLayer()
        paint.alpha = 255
    }
}

class Player(x: Float, groundY: Float) : Fighter(x, groundY) {
    var energy = 100f
    var maxEnergy = 100f
    var auraCharge = 0f
    var auraTier = AuraTier.NONE
    var weapon = WeaponType.FISTS
    var invincibleTimer = 0
    var comboCount = 0
    var comboTimer = 0
    val trail = ArrayDeque<TrailSnapshot>()

    var canDoubleJump = false
    var extraJumpUsed = false
    var canDash = false
    var isDashing = false
    var dashTimer = 0
    var dashCooldown = 0
    var canGroundPound = false
    var isGroundPounding = false
    var hasLifeSteal = false
    var hasRage = false

    fun updateAura() {
        auraTier = when {
            auraCharge >= 90f -> AuraTier.ASCENDANT
            auraCharge >= 55f -> AuraTier.OVERDRIVE
            auraCharge >= 25f -> AuraTier.IGNITION
            else -> AuraTier.NONE
        }
    }

    fun gainAura(amount: Float) {
        auraCharge = (auraCharge + amount).coerceAtMost(100f)
        updateAura()
    }
}

class Enemy(x: Float, groundY: Float, val type: EnemyType, levelScale: Float) : Fighter(x, groundY) {
    val speed = when (type) {
        EnemyType.GRUNT -> 2.4f + levelScale * 0.15f
        EnemyType.RANGED -> 1.6f
        EnemyType.SHIELD -> 1.4f
        EnemyType.DASHER -> 2.0f
        EnemyType.DRONE -> 1.2f
        EnemyType.BOSS -> 1.8f + levelScale * 0.08f
        EnemyType.ELITE -> 2.8f + levelScale * 0.2f
    }
    val damage = when (type) {
        EnemyType.GRUNT -> 6f + levelScale * 1.1f
        EnemyType.RANGED -> 5f + levelScale * 0.9f
        EnemyType.SHIELD -> 7f + levelScale * 1.0f
        EnemyType.DASHER -> 9f + levelScale * 1.2f
        EnemyType.DRONE -> 5f + levelScale * 0.8f
        EnemyType.BOSS -> 14f + levelScale * 2f
        EnemyType.ELITE -> 12f + levelScale * 1.5f
    }
    var fireCooldown = 60
    var dashTimer = 100
    var isDashing = false
    var dashChargeTimer = 0

    init {
        maxHealth = when (type) {
            EnemyType.GRUNT -> 30f + levelScale * 6f
            EnemyType.RANGED -> 22f + levelScale * 5f
            EnemyType.SHIELD -> 55f + levelScale * 8f
            EnemyType.DASHER -> 26f + levelScale * 5f
            EnemyType.DRONE -> 20f + levelScale * 4f
            EnemyType.BOSS -> 140f + levelScale * 20f
            EnemyType.ELITE -> 100f + levelScale * 15f
        }
        health = maxHealth
        if (type == EnemyType.DRONE) {
            noGravity = true
            y = groundY - 110f
        }
    }
}