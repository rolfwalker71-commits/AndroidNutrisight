package ch.rolfwalker.nutrisight.capture

/** Wires the capture module into the app (called once from SyncHooks.installAll). */
object CaptureModule {
    private var installed = false

    fun install() {
        if (installed) return
        installed = true
        // MealDraft.save side effect: learn typical portions and confirmed nutrients of new meals.
        MealActions.onMealSaved += { meal -> MemoryService.onMealSaved(meal) }
    }
}
