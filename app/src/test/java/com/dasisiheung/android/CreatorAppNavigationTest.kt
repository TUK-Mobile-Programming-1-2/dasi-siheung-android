package com.dasisiheung.android

import com.dasisiheung.android.feature.activity.ActivityRoutes
import com.dasisiheung.android.feature.common.CommonRoutes
import com.dasisiheung.android.feature.community.CommunityRoutes
import com.dasisiheung.android.feature.explore.ExploreRoutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CreatorAppNavigationTest {

    @Test fun tappingMyFromActivityPushedOverMyPopsDirectlyToMy() {
        val plan = planCreatorTabSwitch(
            currentRoute = ActivityRoutes.HOME,
            hasMyInBackStack = true,
            targetRoute = CommonRoutes.MY,
        )
        assertEquals(CreatorTabSwitchPlan(popToMyFirst = true, navigateToTarget = false, restoreTargetState = true), plan)
    }

    @Test fun tappingOtherTabsFromActivityPushedOverMyUnwindsMyFirstBeforeNavigating() {
        for (target in listOf(CommunityRoutes.FEED, CommonRoutes.CHAT_LIST)) {
            val plan = planCreatorTabSwitch(
                currentRoute = ActivityRoutes.HOME,
                hasMyInBackStack = true,
                targetRoute = target,
            )
            assertEquals(CreatorTabSwitchPlan(popToMyFirst = true, navigateToTarget = true, restoreTargetState = true), plan)
        }
    }

    @Test fun returningHomeFromApplicationsOverMySkipsTheSavedExploreStack() {
        val plan = planCreatorTabSwitch(
            currentRoute = ActivityRoutes.HOME,
            hasMyInBackStack = true,
            targetRoute = ExploreRoutes.HOME,
        )
        assertTrue(plan.popToMyFirst)
        assertTrue(plan.navigateToTarget)
        assertFalse(plan.restoreTargetState)
    }

    @Test fun returningHomeFromCommunitySkipsTheSavedExploreStack() {
        val plan = planCreatorTabSwitch(
            currentRoute = CommunityRoutes.FEED,
            hasMyInBackStack = false,
            targetRoute = ExploreRoutes.HOME,
        )
        assertFalse(plan.popToMyFirst)
        assertTrue(plan.navigateToTarget)
        assertFalse(plan.restoreTargetState)
    }

    @Test fun tappingTabsFromChatPushedOverMyUnwindsMyFirst() {
        assertEquals(
            CreatorTabSwitchPlan(popToMyFirst = true, navigateToTarget = false, restoreTargetState = true),
            planCreatorTabSwitch(
                currentRoute = CommonRoutes.CHAT_LIST,
                hasMyInBackStack = true,
                targetRoute = CommonRoutes.MY,
            ),
        )
        assertEquals(
            CreatorTabSwitchPlan(popToMyFirst = true, navigateToTarget = true, restoreTargetState = true),
            planCreatorTabSwitch(
                currentRoute = CommonRoutes.CHAT_LIST,
                hasMyInBackStack = true,
                targetRoute = ActivityRoutes.HOME,
            ),
        )
    }

    @Test fun openActivityTabFromDeepDetailOverMyUnwindsToMyBeforeSwitchingToActivityTab() {
        val plan = planCreatorTabSwitch(
            currentRoute = ExploreRoutes.APPLICATION,
            hasMyInBackStack = true,
            targetRoute = ActivityRoutes.HOME,
        )
        assertEquals(CreatorTabSwitchPlan(popToMyFirst = true, navigateToTarget = true, restoreTargetState = true), plan)
    }

    @Test fun switchingFromMyOrWithoutMyInBackStackFollowsStandardTabNavigation() {
        assertEquals(
            CreatorTabSwitchPlan(popToMyFirst = false, navigateToTarget = true, restoreTargetState = true),
            planCreatorTabSwitch(
                currentRoute = CommonRoutes.MY,
                hasMyInBackStack = true,
                targetRoute = ActivityRoutes.HOME,
            ),
        )
        for (current in listOf(ExploreRoutes.HOME, ExploreRoutes.LIST, ActivityRoutes.HOME, null)) {
            assertEquals(
                CreatorTabSwitchPlan(popToMyFirst = false, navigateToTarget = true, restoreTargetState = true),
                planCreatorTabSwitch(
                    currentRoute = current,
                    hasMyInBackStack = false,
                    targetRoute = CommonRoutes.MY,
                ),
            )
        }
    }
}
