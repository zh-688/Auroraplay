package com.github.tvbox.osc.mobile.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivationGateTest {

    @Test fun latestActivationWinsQueuedOlderIsStale() {
        val gate = ActivationGate()
        val first = gate.next()
        val second = gate.next()
        assertFalse(gate.isCurrent(first))
        assertTrue(gate.isCurrent(second))
    }

    @Test fun cancelInvalidatesRunningActivation() {
        val gate = ActivationGate()
        val running = gate.next()
        gate.invalidate()
        assertFalse(gate.isCurrent(running))
        // 取消后再选新接口，新的代次照常生效。
        val next = gate.next()
        assertTrue(gate.isCurrent(next))
    }
}
