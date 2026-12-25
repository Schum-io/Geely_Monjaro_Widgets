package com.geely.os.car;

import android.content.Context;
import android.util.Log;

import com.ecarx.xui.adaptapi.binder.IConnectable;
import com.ecarx.xui.adaptapi.car.Car;
import com.ecarx.xui.adaptapi.car.ICar;
import com.ecarx.xui.adaptapi.car.base.ICarFunction;
import com.ecarx.xui.adaptapi.car.sensor.ISensor;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class GlyCar {

    private static final String TAG = "GlyCar";

    /** GlyCarAreaId.ZONE_ALL: штатный GlyCarImpl передаёт её для свойств без зоны. */
    private static final int ZONE_ALL = 0x80000000;

    private static volatile IGlyCar sInstance;

    private static final boolean SUPPORTED = probe();

    private GlyCar() {}

    /** Есть ли в системе ECarX adaptapi: на машине есть, в эмуляторе нет — там приложение работает без машины. */
    public static boolean isSupported() {
        return SUPPORTED;
    }

    private static boolean probe() {
        try {
            Class.forName("com.ecarx.xui.adaptapi.car.Car");
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "ECarX adaptapi не найден: работаем без машины");
            return false;
        }
    }

    /**
     * Одно подключение на процесс, как в штатном климате (GlyCar.create без слушателя):
     * ICarFunction берётся сразу, после падения сервиса ECarX переподключается сам.
     * Новые Car.create делать нельзя: IConnectable.disconnect() в прошивке пустой, и каждое
     * такое подключение навсегда оставляет свой поток и подписку на сигналы машины.
     */
    public static IGlyCar get(Context context) {
        IGlyCar car = sInstance;
        if (car == null) {
            synchronized (GlyCar.class) {
                car = sInstance;
                if (car == null) {
                    car = new Bridge(Car.create(context.getApplicationContext()));
                    sInstance = car;
                }
            }
        }
        return car;
    }

    private static final class Bridge implements IGlyCar {

        private final ICar mCar;
        private final ICarFunction mCarFunction;
        /**
         * Только для индикации. Чтение и запись не гейтим: CarFunction сам проверяет связь
         * и доступность функции и отвечает 0xFF / false, как видят и штатные приложения.
         */
        private volatile boolean mConnected;
        private final Map<GlyCarValueWatcher, ICarFunction.IFunctionValueWatcher> mWatchers =
                new ConcurrentHashMap<>();
        private final Map<GlyCarSensorWatcher, ISensor.ISensorListener> mSensorListeners =
                new ConcurrentHashMap<>();

        Bridge(ICar car) {
            mCar = car;
            mCarFunction = car.getICarFunction();
            if (car instanceof IConnectable) {
                ((IConnectable) car).registerConnectWatcher(new IConnectable.IConnectWatcher() {
                    @Override
                    public void onConnected() {
                        setConnected(true);
                    }

                    @Override
                    public void onDisConnected() {
                        setConnected(false);
                    }
                });
            } else {
                mConnected = true;
            }
        }

        /** Подписчики перечитывают состояние: о самой связи машина событий не шлёт. */
        private void setConnected(boolean connected) {
            mConnected = connected;
            for (GlyCarValueWatcher watcher : mWatchers.keySet()) {
                watcher.onPropertyChanged(0, 0);
            }
        }

        @Override
        public boolean isConnected() {
            return mConnected;
        }

        @Override
        public int getIntProperty(int propertyId, int areaId) {
            return mCarFunction.getFunctionValue(propertyId, areaId);
        }

        @Override
        public boolean setIntProperty(int propertyId, int areaId, int value) {
            return mCarFunction.setFunctionValue(propertyId, areaId, value);
        }

        @Override
        public int getIntProperty(int propertyId) {
            return mCarFunction.getFunctionValue(propertyId, ZONE_ALL);
        }

        @Override
        public boolean setIntProperty(int propertyId, int value) {
            return mCarFunction.setFunctionValue(propertyId, ZONE_ALL, value);
        }

        @Override
        public float getSensorValue(int sensorType) {
            try {
                ISensor sensor = mCar.getSensorManager();
                if (sensor == null) {
                    return 0f;
                }
                return sensor.getSensorLatestValue(sensorType);
            } catch (Throwable t) {
                Log.w(TAG, "getSensorValue(0x" + Integer.toHexString(sensorType) + ") failed", t);
                return 0f;
            }
        }

        @Override
        public int getSensorEvent(int sensorType) {
            try {
                ISensor sensor = mCar.getSensorManager();
                return sensor == null ? 0 : sensor.getSensorEvent(sensorType);
            } catch (Throwable t) {
                Log.w(TAG, "getSensorEvent(0x" + Integer.toHexString(sensorType) + ") failed", t);
                return 0;
            }
        }

        @Override
        public String sensorStatus(int sensorType) {
            try {
                ISensor sensor = mCar.getSensorManager();
                Object status = sensor == null ? null : sensor.isSensorSupported(sensorType);
                return status == null ? null : String.valueOf(status);
            } catch (Throwable t) {
                Log.w(TAG, "isSensorSupported(0x" + Integer.toHexString(sensorType) + ") failed", t);
                return null;
            }
        }

        /**
         * Возвращает имя FunctionStatus, а не сам enum: в stub-модуле это заглушка,
         * и порядок констант реального enum нам не гарантирован — сравнивать по
         * ordinal() нельзя.
         */
        @Override
        public String supportStatus(int propertyId, int areaId) {
            try {
                Object status = mCarFunction.isFunctionSupported(propertyId, areaId);
                return status == null ? null : String.valueOf(status);
            } catch (Throwable t) {
                Log.w(TAG, "isFunctionSupported(0x" + Integer.toHexString(propertyId) + ") failed", t);
                return null;
            }
        }

        @Override
        public String supportStatus(int propertyId) {
            return supportStatus(propertyId, ZONE_ALL);
        }

        @Override
        public boolean registerValueWatcher(int[] propertyIds, final GlyCarValueWatcher watcher) {
            if (watcher == null) {
                return false;
            }
            ICarFunction.IFunctionValueWatcher w = new ICarFunction.IFunctionValueWatcher() {
                @Override
                public void onFunctionValueChanged(int propertyId, int areaId, int value) {
                    watcher.onPropertyChanged(propertyId, areaId);
                }

                @Override
                public void onCustomizeFunctionValueChanged(int propertyId, int areaId, float value) {
                    watcher.onPropertyChanged(propertyId, areaId);
                }

                @Override
                public void onFunctionChanged(int propertyId) {
                    watcher.onPropertyChanged(propertyId, 0);
                }

                @Override
                public void onSupportedFunctionStatusChanged(int propertyId, int areaId,
                        com.ecarx.xui.adaptapi.FunctionStatus status) {
                    // Штатный климат так включает/гасит кнопки при пуске и глушении двигателя.
                    watcher.onPropertyChanged(propertyId, areaId);
                }

                @Override
                public void onSupportedFunctionValueChanged(int propertyId, int[] supportedValues) {
                }
            };
            mWatchers.put(watcher, w);
            return mCarFunction.registerFunctionValueWatcher(propertyIds, w);
        }

        @Override
        public void unregisterValueWatcher(GlyCarValueWatcher watcher) {
            ICarFunction.IFunctionValueWatcher w = mWatchers.remove(watcher);
            if (w != null) {
                mCarFunction.unregisterFunctionValueWatcher(w);
            }
        }

        @Override
        public boolean registerSensorWatcher(int[] sensorTypes, final GlyCarSensorWatcher watcher) {
            if (watcher == null || sensorTypes == null) {
                return false;
            }
            ISensor sensor = mCar.getSensorManager();
            if (sensor == null) {
                return false;
            }
            ISensor.ISensorListener listener = new ISensor.ISensorListener() {
                @Override
                public void onSensorValueChanged(int sensorType, float value) {
                    watcher.onSensorChanged(sensorType, value);
                }

                @Override
                public void onSensorEventChanged(int sensorType, int event) {
                    watcher.onSensorChanged(sensorType, event);
                }

                @Override
                public void onSensorSupportChanged(int sensorType,
                        com.ecarx.xui.adaptapi.FunctionStatus status) {
                }
            };
            boolean ok = true;
            try {
                for (int sensorType : sensorTypes) {
                    ok &= sensor.registerListener(listener, sensorType);
                }
            } catch (Throwable t) {
                Log.w(TAG, "registerSensorWatcher failed", t);
                return false;
            }
            mSensorListeners.put(watcher, listener);
            return ok;
        }

        @Override
        public void unregisterSensorWatcher(GlyCarSensorWatcher watcher) {
            ISensor.ISensorListener listener = mSensorListeners.remove(watcher);
            if (listener == null) {
                return;
            }
            try {
                ISensor sensor = mCar.getSensorManager();
                if (sensor != null) {
                    sensor.unregisterListener(listener);
                }
            } catch (Throwable t) {
                Log.w(TAG, "unregisterSensorWatcher failed", t);
            }
        }
    }
}
