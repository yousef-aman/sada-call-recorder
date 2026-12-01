package app.sada.shell

import java.util.concurrent.ArrayBlockingQueue

class CoalescedSignal {
    private val queue = ArrayBlockingQueue<Unit>(1)

    fun raise() {
        queue.offer(Unit)
    }

    fun await() {
        queue.take()
    }
}
