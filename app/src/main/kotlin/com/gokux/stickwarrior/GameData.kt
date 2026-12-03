package com.gokux.stickwarrior

import android.content.Context
import android.content.SharedPreferences

/**
 * يحفظ تقدم اللاعب بشكل دائم عبر SharedPreferences:
 * المستوى الحالي، أعلى مستوى مفتوح، العملات، الجواهر،
 * الأسلحة والمهارات المفتوحة، والترقيات المشتراة.
 * (محدث بواسطة GokuX - الإصدار 2.0)
 */
class GameData(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("stick_warrior_save", Context.MODE_PRIVATE)

    // ===== التقدم والمستويات =====
    var currentLevel: Int
        get() = prefs.getInt(KEY_LEVEL, 1)
        set(value) = prefs.edit().putInt(KEY_LEVEL, value).apply()

    var highestUnlockedLevel: Int
        get() = prefs.getInt(KEY_UNLOCKED, 1)
        set(value) = prefs.edit().putInt(KEY_UNLOCKED, value).apply()

    // ===== الموارد =====
    var coins: Int
        get() = prefs.getInt(KEY_COINS, 0)
        set(value) = prefs.edit().putInt(KEY_COINS, value.coerceAtLeast(0)).apply()

    var gems: Int
        get() = prefs.getInt(KEY_GEMS, 0)
        set(value) = prefs.edit().putInt(KEY_GEMS, value.coerceAtLeast(0)).apply()

    // ===== الأسلحة =====
    var hasSword: Boolean
        get() = prefs.getBoolean(KEY_SWORD, false)
        set(value) = prefs.edit().putBoolean(KEY_SWORD, value).apply()

    var hasPlasmaCannon: Boolean
        get() = prefs.getBoolean(KEY_PLASMA, false)
        set(value) = prefs.edit().putBoolean(KEY_PLASMA, value).apply()

    var hasEnergyBlade: Boolean
        get() = prefs.getBoolean(KEY_BLADE, false)
        set(value) = prefs.edit().putBoolean(KEY_BLADE, value).apply()

    // ===== المهارات (Skill Tree) =====
    var hasDoubleJump: Boolean
        get() = prefs.getBoolean(KEY_SKILL_DJUMP, false)
        set(value) = prefs.edit().putBoolean(KEY_SKILL_DJUMP, value).apply()

    var hasDash: Boolean
        get() = prefs.getBoolean(KEY_SKILL_DASH, false)
        set(value) = prefs.edit().putBoolean(KEY_SKILL_DASH, value).apply()

    var hasGroundPound: Boolean
        get() = prefs.getBoolean(KEY_SKILL_GPOUND, false)
        set(value) = prefs.edit().putBoolean(KEY_SKILL_GPOUND, value).apply()

    var hasLifeSteal: Boolean
        get() = prefs.getBoolean(KEY_SKILL_LIFESTEAL, false)
        set(value) = prefs.edit().putBoolean(KEY_SKILL_LIFESTEAL, value).apply()

    var hasRage: Boolean
        get() = prefs.getBoolean(KEY_SKILL_RAGE, false)
        set(value) = prefs.edit().putBoolean(KEY_SKILL_RAGE, value).apply()

    // ===== الترقيات =====
    var healthLevel: Int
        get() = prefs.getInt(KEY_UPG_HP, 0)
        set(value) = prefs.edit().putInt(KEY_UPG_HP, value).apply()

    var damageLevel: Int
        get() = prefs.getInt(KEY_UPG_DMG, 0)
        set(value) = prefs.edit().putInt(KEY_UPG_DMG, value).apply()

    var speedLevel: Int
        get() = prefs.getInt(KEY_UPG_SPD, 0)
        set(value) = prefs.edit().putInt(KEY_UPG_SPD, value).apply()

    // ===== الإعدادات =====
    var soundOn: Boolean
        get() = prefs.getBoolean(KEY_SOUND, true)
        set(value) = prefs.edit().putBoolean(KEY_SOUND, value).apply()

    /** الوضع الليلي (Thème) */
    var nightMode: Boolean
        get() = prefs.getBoolean(KEY_NIGHT_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_NIGHT_MODE, value).apply()

    /** عدد مرات إعادة الضبط (Prestige) - يزيد قوة اللاعب في اللعبة التالية */
    var prestigeCount: Int
        get() = prefs.getInt(KEY_PRESTIGE, 0)
        set(value) = prefs.edit().putInt(KEY_PRESTIGE, value).apply()

    // ===== معادلات القوة الفعلية بعد احتساب الترقيات المشتراة =====
    fun maxHealth(): Float = 100f + healthLevel * 15f + (prestigeCount * 50f)
    fun baseDamage(): Float = 10f + damageLevel * 3f + (prestigeCount * 5f)
    fun moveSpeed(): Float = 6f + speedLevel * 0.6f

    /** تكلفة الترقية التالية تزيد تدريجيًا مع كل مستوى تم شراؤه */
    fun upgradeCost(currentUpgradeLevel: Int): Int = 50 + currentUpgradeLevel * 35

    /** تكلفة إعادة الضبط (Prestige) بالجواهر */
    fun prestigeCost(): Int = 500 + (prestigeCount * 250)

    // ===== إعادة ضبط كل شيء (بداية جديدة) =====
    fun resetProgress() {
        currentLevel = 1
        highestUnlockedLevel = 1
        coins = 0
        gems = 0
        hasSword = false
        hasPlasmaCannon = false
        hasEnergyBlade = false
        hasDoubleJump = false
        hasDash = false
        hasGroundPound = false
        hasLifeSteal = false
        hasRage = false
        healthLevel = 0
        damageLevel = 0
        speedLevel = 0
        prestigeCount = 0
        nightMode = false
    }

    /**
     * دالة "Prestige" (إعادة الضبط مقابل قوة دائمة)
     * تُرجع true لو نجحت العملية، false لو الجواهر مش كفاية
     */
    fun doPrestige(): Boolean {
        val cost = prestigeCost()
        if (gems >= cost) {
            gems -= cost
            prestigeCount++
            // إعادة ضبط الترقيات بس، والاحتفاظ بالجواهر
            healthLevel = 0
            damageLevel = 0
            speedLevel = 0
            hasSword = false
            hasPlasmaCannon = false
            hasEnergyBlade = false
            hasDoubleJump = false
            hasDash = false
            hasGroundPound = false
            hasLifeSteal = false
            hasRage = false
            currentLevel = 1
            highestUnlockedLevel = 1
            return true
        }
        return false
    }

    // ===== دوال الحفظ والاسترجاع (Backup) =====
    /** تصدير التقدم كنص (لمشاركته أو حفظه) */
    fun exportSave(): String {
        return "${currentLevel}|${highestUnlockedLevel}|${coins}|${gems}|" +
                "${hasSword}|${hasPlasmaCannon}|${hasEnergyBlade}|" +
                "${hasDoubleJump}|${hasDash}|${hasGroundPound}|${hasLifeSteal}|${hasRage}|" +
                "${healthLevel}|${damageLevel}|${speedLevel}|${soundOn}|${nightMode}|${prestigeCount}"
    }

    /** استيراد التقدم من نص (يُرجع true لو نجح) */
    fun importSave(data: String): Boolean {
        try {
            val parts = data.split("|")
            if (parts.size < 18) return false
            currentLevel = parts[0].toInt()
            highestUnlockedLevel = parts[1].toInt()
            coins = parts[2].toInt()
            gems = parts[3].toInt()
            hasSword = parts[4].toBoolean()
            hasPlasmaCannon = parts[5].toBoolean()
            hasEnergyBlade = parts[6].toBoolean()
            hasDoubleJump = parts[7].toBoolean()
            hasDash = parts[8].toBoolean()
            hasGroundPound = parts[9].toBoolean()
            hasLifeSteal = parts[10].toBoolean()
            hasRage = parts[11].toBoolean()
            healthLevel = parts[12].toInt()
            damageLevel = parts[13].toInt()
            speedLevel = parts[14].toInt()
            soundOn = parts[15].toBoolean()
            nightMode = parts[16].toBoolean()
            prestigeCount = parts[17].toInt()
            return true
        } catch (e: Exception) {
            return false
        }
    }

    companion object {
        private const val KEY_LEVEL = "level"
        private const val KEY_UNLOCKED = "unlocked"
        private const val KEY_COINS = "coins"
        private const val KEY_GEMS = "gems"
        private const val KEY_SWORD = "sword"
        private const val KEY_PLASMA = "plasma"
        private const val KEY_BLADE = "blade"
        private const val KEY_SKILL_DJUMP = "skill_djump"
        private const val KEY_SKILL_DASH = "skill_dash"
        private const val KEY_SKILL_GPOUND = "skill_gpound"
        private const val KEY_SKILL_LIFESTEAL = "skill_lifesteal"
        private const val KEY_SKILL_RAGE = "skill_rage"
        private const val KEY_UPG_HP = "upg_hp"
        private const val KEY_UPG_DMG = "upg_dmg"
        private const val KEY_UPG_SPD = "upg_spd"
        private const val KEY_SOUND = "sound_on"
        private const val KEY_NIGHT_MODE = "night_mode"
        private const val KEY_PRESTIGE = "prestige_count"

        /** تبدأ الحملة بـ 30 مستوى، وتفتح 30 مستوى إضافية (أصعب) بعد إكمالها */
        const val MAX_LEVEL = 60

        // تكلفة فتح كل مهارة بالجواهر
        const val COST_DOUBLE_JUMP = 60
        const val COST_DASH = 70
        const val COST_GROUND_POUND = 100
        const val COST_LIFE_STEAL = 80
        const val COST_RAGE = 120
    }
}