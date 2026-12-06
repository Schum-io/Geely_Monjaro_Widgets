package com.geely.os.car;

public interface IGlyCar {
    /** Есть ли сейчас связь с сервисом машины (без неё чтение даёт 0, запись — false). */
    boolean isConnected();

    int getIntProperty(int propertyId, int areaId);
    boolean setIntProperty(int propertyId, int areaId, int value);

    /** Варианты без зоны — для свойств с одной зоной (например подогрев руля). */
    int getIntProperty(int propertyId);
    boolean setIntProperty(int propertyId, int value);

    /** Чтение значения сенсора (например уровень топлива в %). */
    float getSensorValue(int sensorType);

    /**
     * Ёмкость топливного бака в литрах из данных машины (ICarInfo). 0, если машина
     * не сообщает значение — тогда используется запасная константа.
     */
    float getFuelTankCapacityLiters();

    /**
     * Имя FunctionStatus: "active" | "notactive" | "notavailable" | "error",
     * либо null, если определить не удалось. Возвращаем строку, а не boolean:
     * решение «доступна ли функция» принимает вызывающий виджет (см.
     * CarProperties.isKnownInactive), а не этот мост.
     */
    String supportStatus(int propertyId);
    String supportStatus(int propertyId, int areaId);

    /** Подписка на изменения значений указанных свойств. */
    boolean registerValueWatcher(int[] propertyIds, GlyCarValueWatcher watcher);
    /** Снять подписку, ранее зарегистрированную с этим [watcher]. */
    void unregisterValueWatcher(GlyCarValueWatcher watcher);

    /** Подписка на изменения значений указанных сенсоров (например уровень топлива). */
    boolean registerSensorWatcher(int[] sensorTypes, GlyCarSensorWatcher watcher);
    /** Снять подписку на сенсоры, ранее зарегистрированную с этим [watcher]. */
    void unregisterSensorWatcher(GlyCarSensorWatcher watcher);
}
