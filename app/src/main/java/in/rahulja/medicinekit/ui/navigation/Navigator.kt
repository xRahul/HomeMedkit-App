package `in`.rahulja.medicinekit.ui.navigation

import androidx.navigation3.runtime.NavKey

class Navigator(val state: NavigationState) {
    fun navigate(route: NavKey) {
        if (route in state.backStacks.keys) {
            state.topLevelRoute = route
        } else {
            val stack = state.backStacks[state.topLevelRoute]
            if (stack != null && stack.lastOrNull() != route) {
                stack.add(route)
            }
        }
    }

    fun navigateAndClearStack(route: NavKey) {
        if (route in state.backStacks.keys) {
            state.topLevelRoute = route
            return
        }
        val stack = state.backStacks[state.topLevelRoute] ?: return
        stack.retainAll(setOf(route))
        if (stack.isEmpty()) {
            stack.add(route)
        }
    }

    fun goBack() {
        val currentStack = state.backStacks[state.topLevelRoute] ?: throw IllegalStateException()
        val currentRoute = currentStack.lastOrNull() ?: state.topLevelRoute

        if (currentRoute == state.topLevelRoute) {
            state.topLevelRoute = state.startRoute
        } else {
            currentStack.removeLastOrNull()
        }
    }
}