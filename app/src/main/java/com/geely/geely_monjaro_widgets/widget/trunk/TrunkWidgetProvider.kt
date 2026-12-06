package com.geely.geely_monjaro_widgets.widget.trunk

import com.geely.geely_monjaro_widgets.R
import com.geely.geely_monjaro_widgets.core.CarProperties
import com.geely.geely_monjaro_widgets.core.ToggleCarWidgetProvider
import com.geely.os.car.IGlyCar

/**
 * Виджет багажника, как кнопка штатной панели управления: по состоянию открывает,
 * закрывает или, если створка едет, ставит её на паузу (см. [CarProperties.trunkCommand]).
 *
 * Чтение состояния — TRUNK_STATE, команда — отдельный командный property TRUNK_COMMAND.
 * Иконка перекрашивается сразу, как машина приняла команду: створка едет несколько
 * секунд, точное состояние потом пришлёт CarStateService по watcher'у TRUNK_STATE.
 */
class TrunkWidgetProvider : ToggleCarWidgetProvider() {

    override val layoutRes = R.layout.widget_trunk
    override val iconViewId = R.id.trunkIcon
    override val actionName = ACTION_TOGGLE_TRUNK

    override fun isActive(car: IGlyCar): Boolean {
        val state = car.getIntProperty(CarProperties.TRUNK_STATE, CarProperties.AREA_TRUNK)
        return CarProperties.isTrunkOpen(state)
    }

    override fun toggle(car: IGlyCar, currentlyActive: Boolean): Boolean {
        val state = car.getIntProperty(CarProperties.TRUNK_STATE, CarProperties.AREA_TRUNK)
        return car.setIntProperty(CarProperties.TRUNK_COMMAND, CarProperties.AREA_TRUNK, commandFor(state))
    }

    // Любая команда сдвигает створку из «полностью закрыт», а такое состояние рисуется открытым.
    override fun activeAfterToggle(wasActive: Boolean): Boolean = true

    override fun iconRes(active: Boolean): Int =
        if (active) R.drawable.ic_trunk_on else R.drawable.ic_trunk_off

    companion object {
        private const val ACTION_TOGGLE_TRUNK =
            "com.geely.geely_monjaro_widgets.action.TOGGLE_TRUNK"

        /** Последняя пауза была при закрытии. Как флаг штатной панели — только в памяти. */
        @Volatile
        private var pausedWhileClosing = false

        /** Команда по нажатию для состояния [state], с учётом и обновлением флага паузы. */
        fun commandFor(state: Int): Int {
            val command = CarProperties.trunkCommand(state, pausedWhileClosing)
            if (command == CarProperties.TRUNK_PAUSE) {
                pausedWhileClosing = state == CarProperties.TRUNK_STATE_MOVE_DOWN ||
                    state == CarProperties.TRUNK_STATE_MOVE_DOWN_BREAK
            } else if (state == CarProperties.TRUNK_STATE_HALF_CLOSE) {
                pausedWhileClosing = false
            }
            return command
        }
    }
}
