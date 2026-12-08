package utb.fai;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

import utb.fai.API.HumiditySensor;
import utb.fai.API.IrrigationSystem;
import utb.fai.Types.FaultType;

/**
 * Trida MQTT klienta pro mereni vhlkosti pudy a rizeni zavlazovaciho systemu.
 *
 * V teto tride implementuje MQTT klienta
 */
public class SoilMoistureMQTTClient {

    private static final long HUMIDITY_PERIOD_SECONDS = 10;
    private static final long IRRIGATION_TIMEOUT_SECONDS = 30;

    // MQTT klient pro komunikaci s brokerem
    private MqttClient client;

    // API pro senzory a zavlazovaci system
    private HumiditySensor humiditySensor;
    private IrrigationSystem irrigationSystem;

    // jedno vlakno pre vsetku pracu (prikazy, periodicke meranie, casovac)
    // -> prikazy sa nespracuvavaju sucasne a nikdy necakaju na casovac
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();

    // zamok pre zdielany stav (zavlaha + casovac)
    private final Object lock = new Object();

    // naplanovane automaticke vypnutie zavlahy
    private ScheduledFuture<?> irrigationTimer;

    /**
     * Vytvori instacni tridy MQTT klienta pro mereni vhlkosti pudy a rizeni
     * zavlazovaciho systemu
     *
     * @param sensor     Senzor vlhkosti
     * @param irrigation Zarizeni pro zavlahu pudy
     */
    public SoilMoistureMQTTClient(HumiditySensor sensor, IrrigationSystem irrigation) {
        this.humiditySensor = sensor;
        this.irrigationSystem = irrigation;
    }

    /**
     * Metoda pro spusteni klienta
     */
    public void start() {
        try {
            client = new MqttClient(Config.BROKER, Config.CLIENT_ID, new MemoryPersistence());
            client.setCallback(new MqttCallbackExtended() {
                @Override
                public void connectComplete(boolean reconnect, String serverURI) {
                    // po znovupripojeni treba znova odoberat topic
                    if (reconnect)
                        executor.execute(SoilMoistureMQTTClient.this::subscribe);
                }

                @Override
                public void connectionLost(Throwable cause) {
                    // automaticky reconnect zariadi Paho
                }

                @Override
                public void messageArrived(String topic, MqttMessage message) {
                    String command = new String(message.getPayload(), StandardCharsets.UTF_8).trim();
                    // spracovanie mimo vlakna Paho (inak by publish mohol zablokovat)
                    executor.execute(() -> handleCommand(command));
                }

                @Override
                public void deliveryComplete(IMqttDeliveryToken token) {
                }
            });

            connect();
            subscribe();

            // prva hodnota hned po pripojeni, potom kazdych 10 s
            executor.scheduleAtFixedRate(this::sendHumidity, 0, HUMIDITY_PERIOD_SECONDS, TimeUnit.SECONDS);
        } catch (MqttException e) {
            // chybu nevypisujeme (vid poznamku pri publish)
        }
    }

    // pripojenie k brokeru - opakuje sa, kym broker nebezi
    private void connect() {
        MqttConnectOptions options = new MqttConnectOptions();
        options.setCleanSession(true);
        options.setAutomaticReconnect(true);
        while (true) {
            try {
                client.connect(options);
                return;
            } catch (MqttException e) {
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    private void subscribe() {
        try {
            client.subscribe(Config.TOPIC_IN);
        } catch (MqttException e) {
            // ignorujeme - pri reconnecte sa subscribe zopakuje
        }
    }

    // ===== Prikazy =====

    private void handleCommand(String command) {
        switch (command) {
            case Config.REQUEST_GET_HUMIDITY -> sendHumidity();
            case Config.REQUEST_GET_STATUS -> sendStatus();
            case Config.REQUEST_START_IRRIGATION -> startIrrigation();
            case Config.REQUEST_STOP_IRRIGATION -> stopIrrigation();
            default -> { } // nezname prikazy ignorujeme
        }
    }

    private void sendHumidity() {
        synchronized (lock) {
            float value = humiditySensor.readRAWValue();
            if (humiditySensor.hasFault()) {
                // neuspesne citanie -> hodnotu neposielame
                sendFault(FaultType.HUMIDITY_SENSOR_FAULT);
            } else {
                publish(Config.RESPONSE_HUMIDITY + ";" + value);
            }
        }
    }

    private void sendStatus() {
        synchronized (lock) {
            publish(Config.RESPONSE_STATUS + ";" + (irrigationSystem.isActive() ? "irrigation_on" : "irrigation_off"));
        }
    }

    private void startIrrigation() {
        synchronized (lock) {
            if (!irrigationSystem.isActive()) {
                irrigationSystem.activate();
                if (irrigationSystem.hasFault() || !irrigationSystem.isActive()) {
                    // aktivacia zlyhala -> neoznamujeme zmenu ako uspesnu
                    sendFault(FaultType.IRRIGATION_SYSTEM_FAULT);
                    return;
                }
            }
            // kazdy start obnovi casovac na 30 s od posledneho startu
            cancelTimer();
            irrigationTimer = executor.schedule(this::stopIrrigation, IRRIGATION_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            sendStatus();
        }
    }

    // vola sa pri prikaze stop-irrigation aj pri automatickom vypnuti
    private void stopIrrigation() {
        synchronized (lock) {
            cancelTimer();
            if (irrigationSystem.isActive()) {
                irrigationSystem.deactivate();
                if (irrigationSystem.hasFault() || irrigationSystem.isActive()) {
                    // deaktivacia zlyhala -> neoznamujeme zmenu ako uspesnu
                    sendFault(FaultType.IRRIGATION_SYSTEM_FAULT);
                    return;
                }
            }
            sendStatus();
        }
    }

    private void cancelTimer() {
        if (irrigationTimer != null) {
            irrigationTimer.cancel(false);
            irrigationTimer = null;
        }
    }

    // ===== Odosielanie =====

    private void sendFault(FaultType type) {
        publish(Config.RESPONSE_FAULT + ";" + type);
    }

    // POZOR: nic nevypisujeme do System.err - testovaci nastroj cita chybovy
    // vystup az na konci, buffer sa zaplni (simulacia tam pise 4x za sekundu)
    // a dalsi zapis by navzdy zablokoval vlakno klienta aj s casovacom
    private void publish(String text) {
        try {
            MqttMessage message = new MqttMessage(text.getBytes(StandardCharsets.UTF_8));
            message.setQos(0);
            client.publish(Config.TOPIC_OUT, message);
        } catch (MqttException e) {
            // sprava sa neodoslala (napr. vypadok spojenia)
        }
    }
}
