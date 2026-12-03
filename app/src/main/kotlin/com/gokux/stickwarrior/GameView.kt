package com.gokux.stickwarrior

import android.content.Context
import android.graphics.*
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.AttributeSet
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import kotlin.random.Random

enum class GameState { SPLASH, MENU, SETTINGS, PLAYING, PAUSED, SHOP, LEVEL_COMPLETE, GAME_OVER, VICTORY }

data class UiButton(val rect: RectF, val label: String, val action: String, val enabled: Boolean = true)

// --- فئات مساعدة للنصوص الطايرة ---
data class FloatingText(var x: Float, var y: Float, var text: String, var color: Int, var alpha: Float = 1f, var vy: Float = -1.5f)

class GameView(context: Context, attrs: AttributeSet? = null) : View(context, attrs), Choreographer.FrameCallback {

    private val gameData = GameData(context)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
    }

    private var screenW = 0f
    private var screenH = 0f
    private var groundY = 0f
    private var initialized = false

    private var state = GameState.SPLASH
    private var splashTimer = 90

    private lateinit var player: Player
    private val enemies = mutableListOf<Enemy>()
    private val particles = mutableListOf<Particle>()
    private val projectiles = mutableListOf<Projectile>()
    private val floatingTexts = mutableListOf<FloatingText>() // نصوص طايرة

    private var currentLevel = 1
    private var levelCoinsEarned = 0
    private var levelGemsEarned = 0
    private var screenFlash = 0f
    private var screenFlashColor = Color.WHITE
    private var ultimateCooldown = 0
    private val floatingRewards = mutableListOf<FloatingReward>()
    private var dashPressedEdge = false
    private var shopTab = 0

    // --- إعدادات المود منيو ---
    private var modMenuOpen = false
    private var btnModMenu: RectF = RectF()
    private var modGodMode = false
    private var modOneHitKill = false

    // --- إعدادات إضافية للتأثيرات ---
    private var isHighGraphics = true
    private var slowMotionTimer = 0

    // ===== إحساس الحركة والتأثيرات (Game Feel) =====
    private var coyoteTimer = 0
    private var jumpBufferTimer = 0
    private var hitStopTimer = 0
    private var shakeTimer = 0
    private var shakeMagnitude = 0f
    private var shakeX = 0f
    private var shakeY = 0f

    private val activePointers = mutableMapOf<Int, String>()
    private val heldActions = mutableSetOf<String>()
    private var attackPressedEdge = false
    private var jumpPressedEdge = false
    private var specialPressedEdge = false

    private lateinit var btnLeft: RectF
    private lateinit var btnRight: RectF
    private lateinit var btnJump: RectF
    private lateinit var btnAttack: RectF
    private lateinit var btnSpecial: RectF
    private lateinit var btnPause: RectF
    private lateinit var btnDash: RectF

    private var menuButtons = listOf<UiButton>()
    private var shopButtons = listOf<UiButton>()
    private var endButtons = listOf<UiButton>()
    private var settingsButtons = listOf<UiButton>()
    private var pauseButtons = listOf<UiButton>()

    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        screenW = w.toFloat()
        screenH = h.toFloat()
        groundY = screenH * 0.78f
        layoutButtons()
        if (!initialized) {
            initialized = true
            player = Player(screenW * 0.15f, groundY)
            applyUpgradesToPlayer()
            currentLevel = gameData.currentLevel
        }
    }

    private fun layoutButtons() {
        val m = screenH * 0.07f
        val s = screenH * 0.11f
        btnLeft = RectF(m, screenH - m - s, m + s, screenH - m)
        btnRight = RectF(m * 2 + s, screenH - m - s, m * 2 + s * 2, screenH - m)
        btnJump = RectF(screenW - m - s, screenH - m * 2 - s * 2, screenW - m, screenH - m * 2 - s)
        btnAttack = RectF(screenW - m - s, screenH - m - s, screenW - m, screenH - m)
        btnSpecial = RectF(screenW - m * 2 - s * 2, screenH - m - s, screenW - m * 2 - s, screenH - m)
        btnPause = RectF(screenW - m - s * 0.6f, m, screenW - m, m + s * 0.6f)
        btnDash = RectF(m, screenH - m - s * 2f - 16f, m + s * 0.7f, screenH - m - s - 16f)
        
        // زر المود منيو
        btnModMenu = RectF(screenW - 80f, 160f, screenW - 20f, 220f)

        menuButtons = listOf(
            UiButton(RectF(screenW * 0.3f, screenH * 0.42f, screenW * 0.7f, screenH * 0.52f), "PLAY", "play"),
            UiButton(RectF(screenW * 0.3f, screenH * 0.56f, screenW * 0.7f, screenH * 0.66f), "SHOP", "shop"),
            UiButton(RectF(screenW * 0.3f, screenH * 0.70f, screenW * 0.7f, screenH * 0.80f), "SETTINGS", "settings")
        )

        pauseButtons = listOf(
            UiButton(RectF(screenW * 0.3f, screenH * 0.42f, screenW * 0.7f, screenH * 0.54f), "RESUME", "resume"),
            UiButton(RectF(screenW * 0.3f, screenH * 0.58f, screenW * 0.7f, screenH * 0.70f), "MAIN MENU", "menu")
        )

        settingsButtons = listOf(
            UiButton(RectF(screenW * 0.25f, screenH * 0.35f, screenW * 0.75f, screenH * 0.45f), if (gameData.soundOn) "SOUND: ON" else "SOUND: OFF", "toggle_sound"),
            UiButton(RectF(screenW * 0.25f, screenH * 0.48f, screenW * 0.75f, screenH * 0.58f), if (isHighGraphics) "GRAPHICS: HIGH" else "GRAPHICS: LOW", "toggle_graphics"),
            UiButton(RectF(screenW * 0.25f, screenH * 0.61f, screenW * 0.75f, screenH * 0.71f), "RESET PROGRESS", "reset"),
            UiButton(RectF(screenW * 0.25f, screenH * 0.74f, screenW * 0.75f, screenH * 0.84f), "BACK", "menu")
        )

        rebuildShopButtons()
        rebuildEndButtons()
    }

    private fun rebuildShopButtons() {
        if (screenW <= 0f) return
        val list = mutableListOf<UiButton>()
        list.add(UiButton(RectF(screenW * 0.1f, screenH * 0.2f, screenW * 0.48f, screenH * 0.28f), "WEAPONS", "shop_tab_0", shopTab != 0))
        list.add(UiButton(RectF(screenW * 0.52f, screenH * 0.2f, screenW * 0.9f, screenH * 0.28f), "SKILLS", "shop_tab_1", shopTab != 1))

        val colW = screenW * 0.26f
        val top = screenH * 0.32f
        val h = screenH * 0.12f
        val top2 = top + h + 36

        if (shopTab == 0) {
            list.add(UiButton(RectF(screenW * 0.08f, top, screenW * 0.08f + colW, top + h), "+HP (${gameData.upgradeCost(gameData.healthLevel)})", "buy_hp"))
            list.add(UiButton(RectF(screenW * 0.08f + colW + 20, top, screenW * 0.08f + colW * 2 + 20, top + h), "+DMG (${gameData.upgradeCost(gameData.damageLevel)})", "buy_dmg"))
            list.add(UiButton(RectF(screenW * 0.08f + colW * 2 + 40, top, screenW * 0.08f + colW * 3 + 40, top + h), "+SPD (${gameData.upgradeCost(gameData.speedLevel)})", "buy_spd"))

            list.add(UiButton(RectF(screenW * 0.08f, top2, screenW * 0.08f + colW, top2 + h), if (gameData.hasSword) "SWORD ✔" else "SWORD (40 GEMS)", "buy_sword", !gameData.hasSword))
            list.add(UiButton(RectF(screenW * 0.08f + colW + 20, top2, screenW * 0.08f + colW * 2 + 20, top2 + h), if (gameData.hasPlasmaCannon) "PLASMA ✔" else "PLASMA (90 GEMS)", "buy_plasma", !gameData.hasPlasmaCannon))
            list.add(UiButton(RectF(screenW * 0.08f + colW * 2 + 40, top2, screenW * 0.08f + colW * 3 + 40, top2 + h), if (gameData.hasEnergyBlade) "BLADE ✔" else "BLADE (150 GEMS)", "buy_blade", !gameData.hasEnergyBlade))
        } else {
            list.add(UiButton(RectF(screenW * 0.08f, top, screenW * 0.08f + colW, top + h), if (gameData.hasDoubleJump) "DBL JUMP ✔" else "DBL JUMP (${GameData.COST_DOUBLE_JUMP}G)", "buy_doublejump", !gameData.hasDoubleJump))
            list.add(UiButton(RectF(screenW * 0.08f + colW + 20, top, screenW * 0.08f + colW * 2 + 20, top + h), if (gameData.hasDash) "DASH ✔" else "DASH (${GameData.COST_DASH}G)", "buy_dash", !gameData.hasDash))
            list.add(UiButton(RectF(screenW * 0.08f + colW * 2 + 40, top, screenW * 0.08f + colW * 3 + 40, top + h), if (gameData.hasGroundPound) "GRND POUND ✔" else "GRND POUND (${GameData.COST_GROUND_POUND}G)", "buy_groundpound", !gameData.hasGroundPound))

            list.add(UiButton(RectF(screenW * 0.08f, top2, screenW * 0.08f + colW, top2 + h), if (gameData.hasLifeSteal) "LIFESTEAL ✔" else "LIFESTEAL (${GameData.COST_LIFE_STEAL}G)", "buy_lifesteal", !gameData.hasLifeSteal))
            list.add(UiButton(RectF(screenW * 0.08f + colW + 20, top2, screenW * 0.08f + colW * 2 + 20, top2 + h), if (gameData.hasRage) "RAGE ✔" else "RAGE (${GameData.COST_RAGE}G)", "buy_rage", !gameData.hasRage))
        }

        list.add(UiButton(RectF(screenW * 0.35f, screenH * 0.86f, screenW * 0.65f, screenH * 0.94f), "BACK", "menu"))
        shopButtons = list
    }

    private fun rebuildEndButtons() {
        if (screenW <= 0f) return
        endButtons = listOf(
            UiButton(RectF(screenW * 0.3f, screenH * 0.58f, screenW * 0.7f, screenH * 0.7f), "CONTINUE", "continue"),
            UiButton(RectF(screenW * 0.3f, screenH * 0.74f, screenW * 0.7f, screenH * 0.86f), "MAIN MENU", "menu")
        )
    }

    private fun applyUpgradesToPlayer() {
        player.maxHealth = gameData.maxHealth()
        player.health = player.maxHealth
        player.weapon = when {
            gameData.hasEnergyBlade -> WeaponType.ENERGY_BLADE
            gameData.hasPlasmaCannon -> WeaponType.PLASMA_CANNON
            gameData.hasSword -> WeaponType.SWORD
            else -> WeaponType.FISTS
        }
        player.canDoubleJump = gameData.hasDoubleJump
        player.canDash = gameData.hasDash
        player.canGroundPound = gameData.hasGroundPound
        player.hasLifeSteal = gameData.hasLifeSteal
        player.hasRage = gameData.hasRage
    }

    // ======================= حلقة اللعبة =======================
    override fun doFrame(frameTimeNanos: Long) {
        update()
        invalidate()
        Choreographer.getInstance().postFrameCallback(this)
    }

    private fun update() {
        if (hitStopTimer > 0) {
            hitStopTimer--
            return
        }
        
        // --- تأثير Slow Motion ---
        if (slowMotionTimer > 0) {
            slowMotionTimer--
            // نقوم بتحديث اللعبة كل 3 إطارات عشان نبطأ الحركة
            if (slowMotionTimer % 3 == 0) {
                if (state == GameState.PLAYING) updateGameplay()
            }
            return
        }

        when (state) {
            GameState.SPLASH -> {
                splashTimer--
                if (splashTimer <= 0) state = GameState.MENU
            }
            GameState.PLAYING -> updateGameplay()
            else -> {}
        }
        
        if (screenFlash > 0f) screenFlash -= 0.06f

        if (shakeTimer > 0) {
            shakeTimer--
            shakeMagnitude *= 0.88f
            shakeX = (Random.nextFloat() * 2f - 1f) * shakeMagnitude
            shakeY = (Random.nextFloat() * 2f - 1f) * shakeMagnitude
        } else {
            shakeX = 0f
            shakeY = 0f
        }
        
        // --- تحديث النصوص الطايرة ---
        val iterator = floatingTexts.iterator()
        while (iterator.hasNext()) {
            val ft = iterator.next()
            ft.y += ft.vy
            ft.alpha -= 0.02f
            if (ft.alpha <= 0f) iterator.remove()
        }
    }

    private fun triggerHitStop(frames: Int) { hitStopTimer = frames }
    private fun triggerShake(magnitude: Float, duration: Int) {
        shakeMagnitude = magnitude
        shakeTimer = duration
    }

    private fun updateGameplay() {
        if (!::player.isInitialized) return
        player.animTime += 0.12f
        player.updateSquash()

        // حركة اللاعب
        val maxSpeed = gameData.moveSpeed()
        var targetVx = 0f
        if (heldActions.contains("left")) { targetVx = -maxSpeed; player.facingRight = false }
        if (heldActions.contains("right")) { targetVx = maxSpeed; player.facingRight = true }

        // مهارة الاندفاع
        if (dashPressedEdge && player.canDash && player.dashCooldown <= 0 && !player.isDashing) {
            player.isDashing = true
            player.dashTimer = 10
            player.dashCooldown = 55
            player.invincibleTimer = maxOf(player.invincibleTimer, 16)
            val dir = if (player.facingRight) 1f else -1f
            player.vx = dir * maxSpeed * 3f
            spawnSparks(player.x, player.y - 60f, Color.parseColor("#00E5FF"))
            if (gameData.soundOn) SoundUtil.jump()
        }
        dashPressedEdge = false
        if (player.dashCooldown > 0) player.dashCooldown--
        if (player.isDashing) {
            player.dashTimer--
            player.vx *= 0.96f
            if (player.dashTimer <= 0) player.isDashing = false
        } else {
            player.vx += (targetVx - player.vx) * 0.3f
            if (kotlin.math.abs(player.vx) < 0.05f) player.vx = 0f
        }

        if (player.state != FighterState.ATTACK && player.state != FighterState.HURT) {
            player.state = if (kotlin.math.abs(player.vx) > 0.3f) FighterState.WALK else FighterState.IDLE
        }
        player.updateKnockback()
        player.x = (player.x + player.vx).coerceIn(screenW * 0.04f, screenW * 0.96f)

        // Coyote Time & Jump Buffer
        if (player.onGround) coyoteTimer = 8 else if (coyoteTimer > 0) coyoteTimer--
        if (jumpPressedEdge) jumpBufferTimer = 8
        jumpPressedEdge = false
        if (jumpBufferTimer > 0) {
            if (player.onGround || coyoteTimer > 0) {
                player.vy = -22f
                player.onGround = false
                coyoteTimer = 0
                jumpBufferTimer = 0
                player.extraJumpUsed = false
                if (gameData.soundOn) SoundUtil.jump()
            } else if (player.canDoubleJump && !player.extraJumpUsed) {
                player.vy = -19f
                player.extraJumpUsed = true
                jumpBufferTimer = 0
                spawnSparks(player.x, player.y - 40f, Color.parseColor("#39FF88"))
                if (gameData.soundOn) SoundUtil.jump()
            } else {
                jumpBufferTimer--
            }
        }

        val wasAirborne = !player.onGround
        player.applyGravity(groundY)
        if (player.onGround) player.extraJumpUsed = false

        // Ground Pound
        if (player.isGroundPounding && player.onGround && wasAirborne) {
            player.isGroundPounding = false
            triggerHitStop(8)
            triggerShake(18f, 14)
            spawnHitParticles(player.x, player.y - 10f, Color.parseColor("#FFD700"))
            val radius = 170f
            val rageMul = if (player.hasRage && player.health < player.maxHealth * 0.25f) 1.4f else 1f
            for (enemy in enemies) {
                if (kotlin.math.abs(enemy.x - player.x) < radius) {
                    val dmg = gameData.baseDamage() * 1.8f * player.auraTier.damageMultiplier * rageMul
                    enemy.takeDamage(dmg)
                    enemy.knockbackVx = if (enemy.x >= player.x) 14f else -14f
                    spawnSparks(enemy.x, enemy.y - 60f, Color.parseColor("#FFD700"))
                }
            }
            if (gameData.soundOn) SoundUtil.explosion()
        }

        if (player.attackCooldown > 0) player.attackCooldown--
        if (player.attackTimer > 0) {
            player.attackTimer--
            if (player.attackTimer == 0 && player.state == FighterState.ATTACK) player.state = FighterState.IDLE
        }
        if (player.hurtTimer > 0) {
            player.hurtTimer--
            if (player.hurtTimer == 0 && player.state == FighterState.HURT) player.state = FighterState.IDLE
        }
        if (player.invincibleTimer > 0) player.invincibleTimer--
        if (player.comboTimer > 0) {
            player.comboTimer--
            if (player.comboTimer == 0) player.comboCount = 0
        }

        if (attackPressedEdge && player.isAlive) {
            if (player.onGround && player.attackCooldown <= 0) {
                performPlayerAttack()
            } else if (!player.onGround && player.canGroundPound && !player.isGroundPounding) {
                player.isGroundPounding = true
                player.vy = 30f
                if (gameData.soundOn) SoundUtil.punch()
            }
        }
        attackPressedEdge = false

        if (specialPressedEdge && gameData.hasEnergyBlade && player.auraCharge >= 100f && ultimateCooldown <= 0) {
            performUltimate()
        }
        specialPressedEdge = false
        if (ultimateCooldown > 0) ultimateCooldown--

        player.energy = (player.energy + 0.25f).coerceAtMost(player.maxEnergy)
        if (player.state != FighterState.ATTACK) {
            player.auraCharge = (player.auraCharge - 0.04f).coerceAtLeast(0f)
            player.updateAura()
        }

        // --- تفعيل المود منيو (God Mode) ---
        if (modGodMode) {
            player.health = player.maxHealth
        }

        updatePlayerTrail(maxSpeed)
        updateEnemies()
        updateProjectiles()
        particles.forEach { it.update() }
        particles.removeAll { it.isDead() }
        floatingRewards.forEach { it.update() }
        floatingRewards.removeAll { !it.alive }

        if (!player.isAlive) {
            state = GameState.GAME_OVER
            return
        }
        if (enemies.isEmpty()) {
            onLevelCleared()
        }
    }

    private fun updatePlayerTrail(maxSpeed: Float) {
        val auraCol = if (player.auraTier == AuraTier.NONE) Color.parseColor("#AAAAAA") else player.auraTier.color
        if (kotlin.math.abs(player.vx) > maxSpeed * 0.6f || player.comboCount > 0) {
            player.trail.addLast(TrailSnapshot(player.x, player.y, player.facingRight, 0.45f, auraCol))
        }
        val it = player.trail.iterator()
        while (it.hasNext()) {
            val t = it.next()
            t.alpha -= 0.06f
            if (t.alpha <= 0f) it.remove()
        }
        if (player.trail.size > 8) player.trail.removeFirst()
    }

    private fun performPlayerAttack() {
        player.state = FighterState.ATTACK
        player.attackTimer = 10
        player.attackCooldown = if (player.weapon == WeaponType.PLASMA_CANNON) 14 else 16
        if (gameData.soundOn) SoundUtil.punch()

        if (player.weapon == WeaponType.PLASMA_CANNON) {
            if (player.energy >= 15f) {
                player.energy -= 15f
                val dir = if (player.facingRight) 1f else -1f
                projectiles.add(Projectile(player.x + dir * 30f, groundY - 70f, dir * 16f, gameData.baseDamage() * 1.4f, true))
            }
            return
        }

        player.comboCount = if (player.comboTimer > 0) (player.comboCount + 1).coerceAtMost(3) else 1
        player.comboTimer = 26
        val isFinisher = player.comboCount >= 3
        val comboMultiplier = when (player.comboCount) { 1 -> 1f; 2 -> 1.25f; else -> 1.6f }

        val range = if (player.weapon == WeaponType.SWORD || player.weapon == WeaponType.ENERGY_BLADE) 95f else 60f
        val meleeBonus = if (player.weapon == WeaponType.SWORD || player.weapon == WeaponType.ENERGY_BLADE) 1.6f else 1f
        val dir = if (player.facingRight) 1f else -1f

        val rageMultiplier = if (player.hasRage && player.health < player.maxHealth * 0.25f) 1.4f else 1f

        for (enemy in enemies) {
            val dx = (enemy.x - player.x) * dir
            if (dx in 0f..range && kotlin.math.abs(enemy.y - player.y) < 50f) {
                var dmg = gameData.baseDamage() * player.auraTier.damageMultiplier * meleeBonus * comboMultiplier * rageMultiplier
                
                // --- تفعيل المود منيو (One Hit Kill) ---
                if (modOneHitKill) dmg = 99999f

                val blocked = enemy.type == EnemyType.SHIELD && !isFinisher
                if (blocked) {
                    dmg *= 0.2f
                    enemy.state = FighterState.BLOCKING
                    enemy.hurtTimer = 12
                    spawnSparks(enemy.x, enemy.y - 60f, Color.parseColor("#90A4AE"))
                } else {
                    spawnSparks(enemy.x, enemy.y - 60f, Color.parseColor("#FFEE58"))
                    player.gainAura(if (isFinisher) 12f else 6f)
                    enemy.knockbackVx = dir * (if (isFinisher) 10f else 5f)
                    if (player.hasLifeSteal) {
                        player.health = (player.health + dmg * 0.15f).coerceAtMost(player.maxHealth)
                    }
                    
                    // --- إضافة النصوص الطايرة ---
                    if (isFinisher) {
                        floatingTexts.add(FloatingText(enemy.x, enemy.y - 100f, "COMBO x3!", Color.YELLOW))
                    }
                    if (modOneHitKill) {
                        floatingTexts.add(FloatingText(enemy.x, enemy.y - 140f, "MOD KILL!", Color.RED))
                    }
                }
                enemy.takeDamage(dmg)
                if (gameData.soundOn) SoundUtil.hit()
                vibrateShort(if (isFinisher) 70 else 40)
                if (isFinisher && !blocked) {
                    triggerHitStop(6)
                    triggerShake(14f, 10)
                    spawnHitParticles(enemy.x, enemy.y - 60f, Color.parseColor("#FFEE58"))
                }
            }
        }
    }

    private fun performUltimate() {
        player.auraCharge = 0f
        player.updateAura()
        ultimateCooldown = 90
        screenFlash = 1f
        screenFlashColor = Color.parseColor("#FFD700")
        triggerShake(20f, 16)
        val dir = if (player.facingRight) 1f else -1f
        projectiles.add(
            Projectile(player.x + dir * 40f, groundY - 70f, dir * 20f, gameData.baseDamage() * 4f, true, isBeam = true)
        )
        if (gameData.soundOn) SoundUtil.blast()
    }

    // ======================= الأعداء =======================
    private fun updateEnemies() {
        for (enemy in enemies) {
            if (!enemy.isAlive) continue
            enemy.animTime += 0.1f
            enemy.updateSquash()
            enemy.updateKnockback()
            val dx = player.x - enemy.x
            val dist = kotlin.math.abs(dx)
            if (!enemy.isDashing && enemy.dashChargeTimer == 0) enemy.facingRight = dx > 0

            when (enemy.type) {
                EnemyType.DASHER -> updateDasherAI(enemy, dx, dist)
                EnemyType.DRONE -> updateDroneAI(enemy)
                EnemyType.RANGED -> updateRangedAI(enemy, dx, dist)
                else -> updateMeleeAI(enemy, dx, dist)
            }

            if (enemy.attackTimer > 0) {
                enemy.attackTimer--
                if (enemy.attackTimer == 0) enemy.state = FighterState.IDLE
            }
            if (enemy.hurtTimer > 0) {
                enemy.hurtTimer--
                if (enemy.hurtTimer == 0 && (enemy.state == FighterState.HURT || enemy.state == FighterState.BLOCKING)) {
                    enemy.state = FighterState.IDLE
                }
            }
            enemy.applyGravity(groundY)
        }

        val deadEnemies = enemies.filter { !it.isAlive }
        for (enemy in deadEnemies) {
            val coinReward = when (enemy.type) {
                EnemyType.GRUNT -> Random.nextInt(4, 9)
                EnemyType.RANGED, EnemyType.SHIELD -> Random.nextInt(6, 12)
                EnemyType.DASHER, EnemyType.DRONE -> Random.nextInt(7, 13)
                EnemyType.BOSS -> Random.nextInt(40, 70)
            }
            val gemReward = when (enemy.type) {
                EnemyType.BOSS -> Random.nextInt(8, 15)
                else -> if (Random.nextFloat() < 0.25f) 1 else 0
            }
            gameData.coins += coinReward
            gameData.gems += gemReward
            levelCoinsEarned += coinReward
            levelGemsEarned += gemReward
            floatingRewards.add(FloatingReward(enemy.x, enemy.y - 70f, screenW - 60f, 55f, false))
            if (gemReward > 0) floatingRewards.add(FloatingReward(enemy.x, enemy.y - 70f, screenW - 60f, 105f, true))
            spawnHitParticles(enemy.x, enemy.y - 70f, Color.parseColor("#39FF88"))
            if (gameData.soundOn) SoundUtil.explosion()
            
            // --- تأثير Slow Motion عند قتل البوس ---
            if (enemy.type == EnemyType.BOSS) {
                slowMotionTimer = 60 // بطء لمدة ثانية
                floatingTexts.add(FloatingText(enemy.x, enemy.y - 100f, "BOSS DEFEATED!", Color.RED))
            }
        }
        enemies.removeAll(deadEnemies)
    }

    private fun updateMeleeAI(enemy: Enemy, dx: Float, dist: Float) {
        val attackRange = 70f
        if (dist > attackRange) {
            enemy.x += if (dx > 0) enemy.speed else -enemy.speed
            enemy.state = FighterState.WALK
        } else {
            if (enemy.state != FighterState.ATTACK) enemy.state = FighterState.IDLE
            enemy.attackCooldown--
            if (enemy.attackCooldown <= 0) {
                enemy.attackCooldown = 70
                enemy.state = FighterState.ATTACK
                enemy.attackTimer = 12
                damagePlayerFrom(enemy)
            }
        }
    }

    private fun updateRangedAI(enemy: Enemy, dx: Float, dist: Float) {
        val attackRange = 420f
        if (dist > attackRange) {
            enemy.x += if (dx > 0) enemy.speed else -enemy.speed
            enemy.state = FighterState.WALK
        } else {
            if (enemy.state != FighterState.ATTACK) enemy.state = FighterState.IDLE
            enemy.fireCooldown--
            if (enemy.fireCooldown <= 0) {
                enemy.fireCooldown = 90
                val dir = if (enemy.facingRight) 1f else -1f
                projectiles.add(Projectile(enemy.x + dir * 20f, enemy.y - 70f, dir * 10f, enemy.damage, false))
                enemy.state = FighterState.ATTACK
                enemy.attackTimer = 10
            }
        }
    }

    private fun updateDroneAI(enemy: Enemy) {
        val dx = player.x - enemy.x
        val dist = kotlin.math.abs(dx)
        val desired = 260f
        if (dist > desired + 40f) enemy.x += if (dx > 0) enemy.speed else -enemy.speed
        else if (dist < desired - 40f) enemy.x -= if (dx > 0) enemy.speed else -enemy.speed
        enemy.facingRight = dx > 0
        if (enemy.state != FighterState.ATTACK) enemy.state = FighterState.IDLE
        enemy.fireCooldown--
        if (enemy.fireCooldown <= 0) {
            enemy.fireCooldown = 75
            val dir = if (enemy.facingRight) 1f else -1f
            projectiles.add(Projectile(enemy.x + dir * 16f, enemy.y, dir * 11f, enemy.damage, false))
            enemy.attackTimer = 8
            enemy.state = FighterState.ATTACK
        }
    }

    private fun updateDasherAI(enemy: Enemy, dx: Float, dist: Float) {
        if (enemy.isDashing) {
            enemy.x += if (enemy.facingRight) enemy.speed * 4.5f else -enemy.speed * 4.5f
            enemy.dashTimer--
            if (kotlin.math.abs(player.x - enemy.x) < 40f) {
                damagePlayerFrom(enemy)
                enemy.isDashing = false
                enemy.dashTimer = 110
            } else if (enemy.dashTimer <= 0) {
                enemy.isDashing = false
                enemy.dashTimer = 110
            }
            return
        }
        if (enemy.dashChargeTimer > 0) {
            enemy.dashChargeTimer--
            enemy.state = FighterState.CHARGING
            if (enemy.dashChargeTimer == 0) {
                enemy.isDashing = true
                enemy.dashTimer = 24
                enemy.facingRight = dx > 0
            }
            return
        }
        when {
            dist in 90f..480f -> {
                enemy.dashChargeTimer = 36
                enemy.state = FighterState.CHARGING
            }
            dist > 480f -> {
                enemy.x += if (dx > 0) enemy.speed else -enemy.speed
                enemy.state = FighterState.WALK
            }
            else -> {
                if (enemy.state != FighterState.ATTACK) enemy.state = FighterState.IDLE
                enemy.attackCooldown--
                if (enemy.attackCooldown <= 0) {
                    enemy.attackCooldown = 60
                    enemy.state = FighterState.ATTACK
                    enemy.attackTimer = 10
                    damagePlayerFrom(enemy)
                }
            }
        }
    }

    private fun damagePlayerFrom(enemy: Enemy) {
        // --- تفعيل المود منيو (God Mode) ---
        if (modGodMode) return

        if (player.isAlive && player.invincibleTimer <= 0) {
            player.takeDamage(enemy.damage)
            player.invincibleTimer = 24
            player.knockbackVx = if (enemy.x <= player.x) 7f else -7f
            spawnSparks(player.x, player.y - 60f, Color.parseColor("#FF5252"))
            triggerShake(6f, 6)
            if (gameData.soundOn) SoundUtil.hit()
            vibrateShort(60)
            floatingTexts.add(FloatingText(player.x, player.y - 120f, "-${enemy.damage} HP", Color.RED))
        }
    }

    private fun updateProjectiles() {
        for (p in projectiles) {
            p.update()
            if (p.x < -50f || p.x > screenW + 50f) p.alive = false
            if (p.fromPlayer) {
                for (enemy in enemies) {
                    if (enemy.isAlive && kotlin.math.abs(enemy.x - p.x) < 40f && kotlin.math.abs(enemy.y - p.y) < 90f) {
                        enemy.takeDamage(p.damage)
                        if (!p.isBeam) player.gainAura(4f)
                        spawnSparks(enemy.x, enemy.y - 60f, Color.parseColor("#00E5FF"))
                        if (!p.isBeam) p.alive = false
                    }
                }
            } else if (player.isAlive && player.invincibleTimer <= 0) {
                if (kotlin.math.abs(player.x - p.x) < 35f && kotlin.math.abs(player.y - p.y) < 90f) {
                    if (!modGodMode) player.takeDamage(p.damage)
                    player.invincibleTimer = 24
                    spawnSparks(player.x, player.y - 60f, Color.parseColor("#FF5252"))
                    p.alive = false
                }
            }
        }
        projectiles.removeAll { !it.alive }
    }

    private fun spawnHitParticles(x: Float, y: Float, color: Int) {
        repeat(10) { particles.add(Particle(x, y, color)) }
    }

    private fun spawnSparks(x: Float, y: Float, color: Int) {
        repeat(8) { particles.add(Particle(x, y, color, isSpark = true)) }
    }

    private fun onLevelCleared() {
        val next = currentLevel + 1
        gameData.highestUnlockedLevel = maxOf(gameData.highestUnlockedLevel, next)
        gameData.currentLevel = next
        state = when {
            currentLevel >= GameData.MAX_LEVEL -> GameState.VICTORY
            currentLevel % 5 == 0 -> GameState.SHOP
            else -> GameState.LEVEL_COMPLETE
        }
    }

    private fun startLevel(level: Int) {
        currentLevel = level.coerceIn(1, GameData.MAX_LEVEL)
        levelCoinsEarned = 0
        levelGemsEarned = 0
        enemies.clear()
        enemies.addAll(generateLevel(currentLevel))
        player.x = screenW * 0.15f
        applyUpgradesToPlayer()
        player.energy = player.maxEnergy
        player.auraCharge = 0f
        player.updateAura()
        player.comboCount = 0
        player.comboTimer = 0
        player.trail.clear()
        player.state = FighterState.IDLE
        player.extraJumpUsed = false
        player.isDashing = false
        player.dashCooldown = 0
        player.isGroundPounding = false
        player.knockbackVx = 0f
        coyoteTimer = 0
        jumpBufferTimer = 0
        floatingRewards.clear()
        floatingTexts.clear()
        slowMotionTimer = 0
        state = GameState.PLAYING
    }

    private fun generateLevel(level: Int): MutableList<Enemy> {
        val list = mutableListOf<Enemy>()
        val scale = level.toFloat()
        if (level % 5 == 0) {
            list.add(Enemy(screenW * 0.75f, groundY, EnemyType.BOSS, scale))
        } else {
            val pool = mutableListOf(EnemyType.GRUNT, EnemyType.GRUNT, EnemyType.GRUNT)
            if (level >= 8) pool.add(EnemyType.RANGED)
            if (level >= 12) pool.add(EnemyType.SHIELD)
            if (level >= 18) pool.add(EnemyType.DASHER)
            if (level >= 25) pool.add(EnemyType.DRONE)
            val count = (2 + level / 4).coerceAtMost(6)
            for (i in 0 until count) {
                val type = pool[Random.nextInt(pool.size)]
                val spawnX = screenW * (0.45f + 0.45f * i / count.coerceAtLeast(1))
                list.add(Enemy(spawnX, groundY, type, scale))
            }
        }
        return list
    }

    private fun vibrateShort(ms: Long) {
        val v = vibrator ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(ms)
            }
        } catch (_: Exception) {}
    }

    // ======================= الرسم =======================
    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.translate(shakeX, shakeY)
        drawBackground(canvas)
        when (state) {
            GameState.SPLASH -> drawSplash(canvas)
            GameState.MENU -> drawMenu(canvas)
            GameState.SETTINGS -> drawSettings(canvas)
            GameState.PLAYING, GameState.PAUSED -> {
                drawGameplay(canvas)
                if (state == GameState.PAUSED) drawPauseOverlay(canvas)
            }
            GameState.SHOP -> drawShop(canvas)
            GameState.LEVEL_COMPLETE -> drawEndScreen(canvas, "LEVEL $currentLevel COMPLETE!", Color.parseColor("#39FF88"))
            GameState.GAME_OVER -> drawEndScreen(canvas, "GAME OVER", Color.parseColor("#FF1744"))
            GameState.VICTORY -> drawEndScreen(canvas, "CAMPAIGN COMPLETE!", Color.parseColor("#FFD700"))
        }
        canvas.restore()
        if (screenFlash > 0f) {
            paint.style = Paint.Style.FILL
            paint.clearShadowLayer()
            paint.color = screenFlashColor
            paint.alpha = (screenFlash * 120).toInt().coerceIn(0, 180)
            canvas.drawRect(0f, 0f, screenW, screenH, paint)
            paint.alpha = 255
        }
    }

    private fun drawBackground(canvas: Canvas) {
        val theme = ArenaThemes.forLevel(currentLevel.coerceAtLeast(1))
        paint.shader = LinearGradient(0f, 0f, 0f, screenH, theme.skyTop, theme.skyBottom, Shader.TileMode.CLAMP)
        paint.style = Paint.Style.FILL
        canvas.drawRect(0f, 0f, screenW, screenH, paint)
        paint.shader = null

        paint.color = theme.skylineColor
        val buildingCount = 10
        val bw = screenW / buildingCount
        for (i in 0 until buildingCount) {
            val bh = groundY * (0.15f + ((i * 37) % 10) / 22f)
            canvas.drawRect(i * bw, groundY - bh, i * bw + bw * 0.8f, groundY, paint)
        }

        paint.color = theme.groundFill
        canvas.drawRect(0f, groundY, screenW, screenH, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = theme.lineGlow
        paint.setShadowLayer(18f, 0f, 0f, theme.lineGlow)
        canvas.drawLine(0f, groundY, screenW, groundY, paint)
        paint.clearShadowLayer()
    }

    private fun drawSplash(canvas: Canvas) {
        textPaint.textSize = screenW * 0.085f
        textPaint.color = Color.parseColor("#FF1744")
        textPaint.setShadowLayer(30f, 0f, 0f, textPaint.color)
        canvas.drawText("STICK WARRIOR", screenW / 2f, screenH * 0.45f, textPaint)
        textPaint.textSize = screenW * 0.045f
        textPaint.color = Color.parseColor("#39FF88")
        textPaint.setShadowLayer(20f, 0f, 0f, textPaint.color)
        canvas.drawText("AURA RISING", screenW / 2f, screenH * 0.53f, textPaint)
        textPaint.clearShadowLayer()
    }

    private fun drawMenu(canvas: Canvas) {
        textPaint.textSize = screenW * 0.075f
        textPaint.color = Color.parseColor("#FF1744")
        textPaint.setShadowLayer(26f, 0f, 0f, textPaint.color)
        canvas.drawText("STICK WARRIOR", screenW / 2f, screenH * 0.25f, textPaint)
        textPaint.clearShadowLayer()
        drawButtons(canvas, menuButtons, Color.parseColor("#2979FF"))

        textPaint.textSize = screenW * 0.032f
        textPaint.color = Color.WHITE
        canvas.drawText("Level ${gameData.highestUnlockedLevel} / ${GameData.MAX_LEVEL}", screenW / 2f, screenH * 0.9f, textPaint)
    }

    private fun drawSettings(canvas: Canvas) {
        textPaint.textSize = screenW * 0.06f
        textPaint.color = Color.WHITE
        canvas.drawText("SETTINGS", screenW / 2f, screenH * 0.22f, textPaint)
        
        // تحديث نصوص الأزرار
        settingsButtons = settingsButtons.mapIndexed { index, b ->
            when (index) {
                0 -> b.copy(label = if (gameData.soundOn) "SOUND: ON" else "SOUND: OFF")
                1 -> b.copy(label = if (isHighGraphics) "GRAPHICS: HIGH" else "GRAPHICS: LOW")
                else -> b
            }
        }
        drawButtons(canvas, settingsButtons, Color.parseColor("#2979FF"))
    }

    private fun drawShop(canvas: Canvas) {
        rebuildShopButtons()
        textPaint.textSize = screenW * 0.05f
        textPaint.color = Color.parseColor("#FFD700")
        textPaint.setShadowLayer(16f, 0f, 0f, textPaint.color)
        canvas.drawText("SHOP", screenW / 2f, screenH * 0.1f, textPaint)
        textPaint.clearShadowLayer()

        textPaint.textSize = screenW * 0.032f
        textPaint.color = Color.WHITE
        canvas.drawText("Coins: ${gameData.coins}   Gems: ${gameData.gems}", screenW / 2f, screenH * 0.15f, textPaint)

        drawButtons(canvas, shopButtons, Color.parseColor("#FF6D00"))
    }

    private fun drawEndScreen(canvas: Canvas, title: String, color: Int) {
        rebuildEndButtons()
        textPaint.textSize = screenW * 0.065f
        textPaint.color = color
        textPaint.setShadowLayer(24f, 0f, 0f, color)
        canvas.drawText(title, screenW / 2f, screenH * 0.3f, textPaint)
        textPaint.clearShadowLayer()

        textPaint.textSize = screenW * 0.04f
        textPaint.color = Color.WHITE
        canvas.drawText("+$levelCoinsEarned Coins   +$levelGemsEarned Gems", screenW / 2f, screenH * 0.4f, textPaint)

        drawButtons(canvas, endButtons, Color.parseColor("#39FF88"))
    }

    private fun drawPauseOverlay(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.clearShadowLayer()
        paint.color = Color.BLACK
        paint.alpha = 160
        canvas.drawRect(0f, 0f, screenW, screenH, paint)
        paint.alpha = 255
        textPaint.textSize = screenW * 0.065f
        textPaint.color = Color.WHITE
        canvas.drawText("PAUSED", screenW / 2f, screenH * 0.3f, textPaint)
        drawButtons(canvas, pauseButtons, Color.parseColor("#2979FF"))
    }

    private fun drawButtons(canvas: Canvas, buttons: List<UiButton>, glowColor: Int) {
        for (b in buttons) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 4f
            paint.color = if (b.enabled) glowColor else Color.DKGRAY
            paint.setShadowLayer(16f, 0f, 0f, paint.color)
            canvas.drawRoundRect(b.rect, 18f, 18f, paint)
            paint.clearShadowLayer()

            textPaint.textSize = b.rect.height() * 0.38f
            textPaint.color = if (b.enabled) Color.WHITE else Color.GRAY
            canvas.drawText(b.label, b.rect.centerX(), b.rect.centerY() + textPaint.textSize * 0.35f, textPaint)
        }
    }

    private fun drawGameplay(canvas: Canvas) {
        drawTrail(canvas)

        for (enemy in enemies) {
            val color = when (enemy.type) {
                EnemyType.BOSS -> Color.parseColor("#FF1744")
                EnemyType.RANGED -> Color.parseColor("#AB47BC")
                EnemyType.SHIELD -> Color.parseColor("#64B5F6")
                EnemyType.DASHER -> if (enemy.state == FighterState.CHARGING && enemy.dashChargeTimer % 8 < 4) Color.WHITE else Color.parseColor("#FF3D00")
                EnemyType.DRONE -> Color.parseColor("#00E5FF")
                EnemyType.GRUNT -> Color.parseColor("#E0E0E0")
            }
            val scale = if (enemy.type == EnemyType.BOSS) 1.6f else 1f
            enemy.drawStickman(canvas, paint, color, color, scale)
            drawHealthBarAbove(canvas, enemy, if (enemy.type == EnemyType.BOSS) 150f else 90f)
        }

        val rageActive = player.hasRage && player.health < player.maxHealth * 0.25f
        val auraColor = when {
            rageActive -> Color.parseColor("#FF1744")
            player.auraTier == AuraTier.NONE -> Color.TRANSPARENT
            else -> player.auraTier.color
        }
        val bodyColor = if (rageActive) Color.parseColor("#FF8A80") else Color.WHITE
        player.drawStickman(canvas, paint, bodyColor, auraColor, 1f, player.weapon)

        for (p in particles) p.draw(canvas, paint)

        for (r in floatingRewards) {
            paint.style = Paint.Style.FILL
            paint.clearShadowLayer()
            paint.color = if (r.isGem) Color.parseColor("#AB47BC") else Color.parseColor("#FFD700")
            paint.setShadowLayer(12f, 0f, 0f, paint.color)
            canvas.drawCircle(r.x, r.y, 8f, paint)
            paint.clearShadowLayer()
        }

        for (p in projectiles) {
            paint.style = Paint.Style.FILL
            paint.clearShadowLayer()
            paint.color = if (p.fromPlayer) Color.parseColor("#00E5FF") else Color.parseColor("#FF1744")
            paint.setShadowLayer(20f, 0f, 0f, paint.color)
            canvas.drawCircle(p.x, p.y, p.radius, paint)
            paint.clearShadowLayer()
        }
        
        // --- رسم النصوص الطايرة ---
        for (ft in floatingTexts) {
            textPaint.color = ft.color
            textPaint.alpha = (ft.alpha * 255).toInt().coerceIn(0, 255)
            textPaint.textSize = 40f
            canvas.drawText(ft.text, ft.x, ft.y, textPaint)
        }
        textPaint.alpha = 255

        drawHud(canvas)
        drawControls(canvas)
        
        // --- رسم زر المود منيو ---
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#AA000000")
        canvas.drawCircle(btnModMenu.centerX(), btnModMenu.centerY(), 30f, paint)
        textPaint.textSize = 30f
        textPaint.color = Color.WHITE
        canvas.drawText("⚙️", btnModMenu.centerX(), btnModMenu.centerY() + 10f, textPaint)
        
        if (modMenuOpen) {
            drawModMenu(canvas)
        }
    }

    private fun drawModMenu(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#DD000000")
        canvas.drawRect(screenW * 0.2f, screenH * 0.2f, screenW * 0.8f, screenH * 0.7f, paint)
        
        textPaint.textSize = 40f
        textPaint.color = Color.RED
        canvas.drawText("MOD MENU", screenW / 2f, screenH * 0.25f, textPaint)
        
        textPaint.textSize = 30f
        textPaint.color = Color.WHITE
        canvas.drawText(if (modGodMode) "GOD MODE: ON" else "GOD MODE: OFF", screenW / 2f, screenH * 0.35f, textPaint)
        canvas.drawText(if (modOneHitKill) "ONE HIT KILL: ON" else "ONE HIT KILL: OFF", screenW / 2f, screenH * 0.45f, textPaint)
        canvas.drawText("+10000 COINS", screenW / 2f, screenH * 0.55f, textPaint)
        canvas.drawText("+1000 GEMS", screenW / 2f, screenH * 0.65f, textPaint)
        
        textPaint.textSize = 20f
        textPaint.color = Color.GRAY
        canvas.drawText("(اضغط في أي مكان للإغلاق)", screenW / 2f, screenH * 0.68f, textPaint)
    }

    private fun drawTrail(canvas: Canvas) {
        for (t in player.trail) {
            paint.style = Paint.Style.FILL
            paint.clearShadowLayer()
            paint.color = t.color
            paint.alpha = (t.alpha * 130).toInt().coerceIn(0, 130)
            canvas.drawRoundRect(t.x - 13f, t.y - 90f, t.x + 13f, t.y, 14f, 14f, paint)
        }
        paint.alpha = 255
    }

    private fun drawHealthBarAbove(canvas: Canvas, f: Fighter, offset: Float) {
        val barW = 60f
        val top = f.y - offset
        paint.style = Paint.Style.FILL
        paint.clearShadowLayer()
        paint.color = Color.DKGRAY
        canvas.drawRect(f.x - barW / 2, top, f.x + barW / 2, top + 8f, paint)
        paint.color = Color.parseColor("#FF1744")
        canvas.drawRect(f.x - barW / 2, top, f.x - barW / 2 + barW * (f.health / f.maxHealth).coerceIn(0f, 1f), top + 8f, paint)
    }

    private fun drawHud(canvas: Canvas) {
        val barW = screenW * 0.4f
        val barH = screenH * 0.035f
        paint.style = Paint.Style.FILL
        paint.clearShadowLayer()
        paint.color = Color.DKGRAY
        canvas.drawRect(30f, 30f, 30f + barW, 30f + barH, paint)
        paint.color = Color.parseColor("#FF1744")
        paint.setShadowLayer(10f, 0f, 0f, paint.color)
        canvas.drawRect(30f, 30f, 30f + barW * (player.health / player.maxHealth).coerceIn(0f, 1f), 30f + barH, paint)
        paint.clearShadowLayer()

        val energyY = 30f + barH + 12f
        paint.color = Color.DKGRAY
        canvas.drawRect(30f, energyY, 30f + barW, energyY + barH * 0.7f, paint)
        paint.color = Color.parseColor("#00E5FF")
        paint.setShadowLayer(10f, 0f, 0f, paint.color)
        canvas.drawRect(30f, energyY, 30f + barW * (player.auraCharge / 100f), energyY + barH * 0.7f, paint)
        paint.clearShadowLayer()

        textPaint.textAlign = Paint.Align.RIGHT
        textPaint.textSize = screenW * 0.04f
        textPaint.color = Color.parseColor("#FFD700")
        textPaint.setShadowLayer(10f, 0f, 0f, textPaint.color)
        canvas.drawText("COINS ${gameData.coins}", screenW - 30f, 60f, textPaint)
        textPaint.color = Color.parseColor("#AB47BC")
        textPaint.setShadowLayer(10f, 0f, 0f, textPaint.color)
        canvas.drawText("GEMS ${gameData.gems}", screenW - 30f, 110f, textPaint)
        textPaint.clearShadowLayer()
        textPaint.textAlign = Paint.Align.CENTER

        if (player.auraTier != AuraTier.NONE) {
            textPaint.textSize = screenW * 0.032f
            textPaint.color = player.auraTier.color
            textPaint.setShadowLayer(14f, 0f, 0f, textPaint.color)
            canvas.drawText(player.auraTier.label, player.x, player.y - 180f, textPaint)
            textPaint.clearShadowLayer()
        }

        if (player.comboCount > 1 && player.comboTimer > 0) {
            textPaint.textSize = screenW * 0.045f
            textPaint.color = Color.parseColor("#FFD700")
            textPaint.setShadowLayer(14f, 0f, 0f, textPaint.color)
            canvas.drawText("COMBO x${player.comboCount}", screenW / 2f, screenH * 0.16f, textPaint)
            textPaint.clearShadowLayer()
        }

        val boss = enemies.firstOrNull { it.type == EnemyType.BOSS }
        if (boss != null) {
            val barW2 = screenW * 0.55f
            val left = (screenW - barW2) / 2f
            val top = screenH * 0.06f
            paint.style = Paint.Style.FILL
            paint.clearShadowLayer()
            paint.color = Color.DKGRAY
            canvas.drawRect(left, top, left + barW2, top + 18f, paint)
            paint.color = Color.parseColor("#FF1744")
            paint.setShadowLayer(14f, 0f, 0f, paint.color)
            canvas.drawRect(left, top, left + barW2 * (boss.health / boss.maxHealth).coerceIn(0f, 1f), top + 18f, paint)
            paint.clearShadowLayer()
            textPaint.textSize = screenW * 0.028f
            textPaint.color = Color.WHITE
            canvas.drawText("BOSS", screenW / 2f, top - 8f, textPaint)
        } else {
            textPaint.textSize = screenW * 0.032f
            textPaint.color = Color.WHITE
            canvas.drawText("LEVEL $currentLevel", screenW / 2f, 60f, textPaint)
        }
    }

    private fun drawControls(canvas: Canvas) {
        drawCircleButton(canvas, btnLeft, "<", heldActions.contains("left"))
        drawCircleButton(canvas, btnRight, ">", heldActions.contains("right"))
        drawCircleButton(canvas, btnJump, "UP", false)
        drawCircleButton(canvas, btnAttack, "HIT", false)
        drawCircleButton(canvas, btnSpecial, "*", gameData.hasEnergyBlade && player.auraCharge >= 100f)
        drawCircleButton(canvas, btnPause, "||", false)
        if (gameData.hasDash) {
            drawCircleButton(canvas, btnDash, "DASH", player.dashCooldown <= 0)
        }
    }

    private fun drawCircleButton(canvas: Canvas, rect: RectF, label: String, active: Boolean) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5f
        paint.color = if (active) Color.parseColor("#39FF88") else Color.parseColor("#90A4AE")
        paint.setShadowLayer(if (active) 22f else 10f, 0f, 0f, paint.color)
        canvas.drawOval(rect, paint)
        paint.clearShadowLayer()
        textPaint.textSize = rect.height() * 0.32f
        textPaint.color = Color.WHITE
        canvas.drawText(label, rect.centerX(), rect.centerY() + textPaint.textSize * 0.35f, textPaint)
    }

    // ======================= اللمس =======================
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val index = event.actionIndex
        val pointerId = event.getPointerId(index)
        val x = event.getX(index)
        val y = event.getY(index)

        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> handleDown(pointerId, x, y)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> handleUp(pointerId)
            MotionEvent.ACTION_CANCEL -> {
                activePointers.clear()
                heldActions.clear()
            }
        }
        return true
    }

    private fun handleDown(pointerId: Int, x: Float, y: Float) {
        // --- التعامل مع زر المود منيو ---
        if (btnModMenu.contains(x, y)) {
            modMenuOpen = !modMenuOpen
            return
        }
        
        // --- التعامل مع أزرار المود منيو لو مفتوح ---
        if (modMenuOpen) {
            if (y in screenH * 0.33f..screenH * 0.38f) {
                modGodMode = !modGodMode
            } else if (y in screenH * 0.43f..screenH * 0.48f) {
                modOneHitKill = !modOneHitKill
            } else if (y in screenH * 0.53f..screenH * 0.58f) {
                gameData.coins += 10000
            } else if (y in screenH * 0.63f..screenH * 0.68f) {
                gameData.gems += 1000
            } else {
                modMenuOpen = false
            }
            return
        }

        when (state) {
            GameState.PLAYING -> when {
                btnPause.contains(x, y) -> state = GameState.PAUSED
                btnLeft.contains(x, y) -> { activePointers[pointerId] = "left"; heldActions.add("left") }
                btnRight.contains(x, y) -> { activePointers[pointerId] = "right"; heldActions.add("right") }
                btnJump.contains(x, y) -> jumpPressedEdge = true
                btnAttack.contains(x, y) -> attackPressedEdge = true
                btnSpecial.contains(x, y) -> specialPressedEdge = true
                btnDash.contains(x, y) -> dashPressedEdge = true
            }
            GameState.MENU -> handleButtonTap(menuButtons, x, y)
            GameState.SETTINGS -> handleButtonTap(settingsButtons, x, y)
            GameState.SHOP -> handleButtonTap(shopButtons, x, y)
            GameState.PAUSED -> handleButtonTap(pauseButtons, x, y)
            GameState.LEVEL_COMPLETE, GameState.GAME_OVER, GameState.VICTORY -> handleButtonTap(endButtons, x, y)
            else -> {}
        }
    }

    private fun handleUp(pointerId: Int) {
        val action = activePointers.remove(pointerId)
        if (action != null) heldActions.remove(action)
    }

    private fun handleButtonTap(buttons: List<UiButton>, x: Float, y: Float) {
        for (b in buttons) {
            if (b.enabled && b.rect.contains(x, y)) {
                onAction(b.action)
                return
            }
        }
    }

    private fun onAction(action: String) {
        when (action) {
            "play" -> startLevel(gameData.currentLevel)
            "shop" -> state = GameState.SHOP
            "settings" -> state = GameState.SETTINGS
            "resume" -> state = GameState.PLAYING
            "menu" -> state = GameState.MENU
            "continue" -> startLevel(currentLevel + 1)
            "toggle_sound" -> gameData.soundOn = !gameData.soundOn
            "toggle_graphics" -> isHighGraphics = !isHighGraphics
            "reset" -> gameData.resetProgress()
            "shop_tab_0" -> shopTab = 0
            "shop_tab_1" -> shopTab = 1
            "buy_doublejump" -> buyWeapon(GameData.COST_DOUBLE_JUMP) { gameData.hasDoubleJump = true; player.canDoubleJump = true }
            "buy_dash" -> buyWeapon(GameData.COST_DASH) { gameData.hasDash = true; player.canDash = true }
            "buy_groundpound" -> buyWeapon(GameData.COST_GROUND_POUND) { gameData.hasGroundPound = true; player.canGroundPound = true }
            "buy_lifesteal" -> buyWeapon(GameData.COST_LIFE_STEAL) { gameData.hasLifeSteal = true; player.hasLifeSteal = true }
            "buy_rage" -> buyWeapon(GameData.COST_RAGE) { gameData.hasRage = true; player.hasRage = true }
            "buy_hp" -> buyStatUpgrade({ gameData.healthLevel }) { gameData.healthLevel++ }
            "buy_dmg" -> buyStatUpgrade({ gameData.damageLevel }) { gameData.damageLevel++ }
            "buy_spd" -> buyStatUpgrade({ gameData.speedLevel }) { gameData.speedLevel++ }
            "buy_sword" -> buyWeapon(40) { gameData.hasSword = true }
            "buy_plasma" -> buyWeapon(90) { gameData.hasPlasmaCannon = true }
            "buy_blade" -> buyWeapon(150) { gameData.hasEnergyBlade = true }
        }
    }

    private fun buyStatUpgrade(getLevel: () -> Int, increment: () -> Unit) {
        val cost = gameData.upgradeCost(getLevel())
        if (gameData.coins >= cost) {
            gameData.coins -= cost
            increment()
            if (gameData.soundOn) SoundUtil.powerUp()
        }
    }

    private fun buyWeapon(cost: Int, unlock: () -> Unit) {
        if (gameData.gems >= cost) {
            gameData.gems -= cost
            unlock()
            if (gameData.soundOn) SoundUtil.powerUp()
        }
    }
}