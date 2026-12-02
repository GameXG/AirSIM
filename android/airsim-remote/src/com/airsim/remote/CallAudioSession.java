package com.airsim.remote;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/** Full-duplex 8 kHz PCM16 over the host's authenticated VoWLAN PCM gateway. */
public final class CallAudioSession {
    public interface Listener {
        void onState(String state);
        void onError(String message);
    }

    private static final int SAMPLE_RATE = 8_000;
    private static final int FRAME_BYTES = 320;

    private final Context context;
    private final RemoteHost host;
    private final String callId;
    private final Listener listener;
    private final byte[] secret;
    private volatile boolean running;
    private volatile boolean muted;
    private volatile boolean speaker;
    private Socket socket;
    private OutputStream output;
    private AudioRecord recorder;
    private AudioTrack player;
    private AudioManager audioManager;
    private final AudioManager.OnAudioFocusChangeListener focusListener = change -> {};
    private Thread captureThread;
    private Thread playbackThread;

    public CallAudioSession(Context context, RemoteHost host, String callId,
                            Listener listener) {
        this.context = context.getApplicationContext();
        this.host = host;
        this.callId = callId;
        this.listener = listener;
        this.secret = host.secretBytes();
    }

    public synchronized boolean start() {
        if (running) return true;
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            listener.onError("缺少麦克风权限");
            return false;
        }
        try {
            if (secret.length != 32) throw new IOException("配对密钥无效");
            socket = new Socket();
            socket.connect(new InetSocketAddress(host.host, host.pcmPort), 5_000);
            socket.setSoTimeout(5_000);
            socket.setTcpNoDelay(true);
            output = socket.getOutputStream();
            String nonce = nonce();
            long timestamp = System.currentTimeMillis() / 1000L + host.clockOffsetSeconds;
            String canonical = VoWLANAuth.canonicalRequest(
                    "PCM", "/v1/pcm", new byte[0], timestamp, nonce);
            String signature = VoWLANAuth.sign(secret, canonical);
            String preface = "AIRSIMVWL1 " + timestamp + " " + nonce + " " + signature + "\n";
            output.write(preface.getBytes(StandardCharsets.US_ASCII));
            output.flush();
            InputStream input = new BufferedInputStream(socket.getInputStream());
            byte[] ready = "AIRSIMREADY".getBytes(StandardCharsets.US_ASCII);
            int read = 0;
            while (read < ready.length) {
                int count = input.read(ready, read, ready.length - read);
                if (count < 0) throw new IOException("PCM 认证响应不完整");
                read += count;
            }
            String readyText = new String(ready, StandardCharsets.US_ASCII);
            if (!"AIRSIMREADY".equals(readyText)) {
                throw new IOException("PCM 认证失败");
            }
            socket.setSoTimeout(0);
            configureAudio();
            running = true;
            captureThread = new Thread(this::captureLoop, "airsim-remote-uplink");
            playbackThread = new Thread(() -> playbackLoop(input), "airsim-remote-downlink");
            captureThread.start();
            playbackThread.start();
            listener.onState("双向音频已连接");
            return true;
        } catch (Exception error) {
            listener.onError(error.getMessage() == null
                    ? "音频连接失败" : error.getMessage());
            stop();
            return false;
        }
    }

    private void configureAudio() throws IOException {
        audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audioManager != null) {
            audioManager.requestAudioFocus(focusListener, AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
            audioManager.setMode(AudioManager.MODE_IN_COMMUNICATION);
            audioManager.setSpeakerphoneOn(speaker);
        }
        int minRecord = AudioRecord.getMinBufferSize(SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        int recordBuffer = Math.max(minRecord > 0 ? minRecord : FRAME_BYTES * 4, FRAME_BYTES * 4);
        int source = MediaRecorder.AudioSource.VOICE_COMMUNICATION;
        recorder = new AudioRecord(source, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, recordBuffer);
        if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
            recorder.release();
            recorder = new AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, recordBuffer);
        }
        if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
            recorder.release();
            recorder = null;
            throw new IOException("麦克风不可用");
        }
        recorder.startRecording();

        int minTrack = AudioTrack.getMinBufferSize(SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        int trackBuffer = Math.max(minTrack > 0 ? minTrack : FRAME_BYTES * 4, FRAME_BYTES * 4);
        try {
            player = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(trackBuffer)
                    .build();
        } catch (RuntimeException unsupported) {
            player = new AudioTrack(AudioManager.STREAM_VOICE_CALL, SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    trackBuffer, AudioTrack.MODE_STREAM);
        }
        if (player.getState() != AudioTrack.STATE_INITIALIZED) {
            player.release();
            player = null;
            throw new IOException("扬声器不可用");
        }
        player.play();
    }

    private void captureLoop() {
        byte[] frame = new byte[FRAME_BYTES];
        try {
            while (running) {
                int count = recorder.read(frame, 0, frame.length);
                if (count <= 0) break;
                if (muted || output == null) continue;
                output.write(frame, 0, count);
                output.flush();
            }
        } catch (Exception error) {
            if (running) listener.onError("麦克风上行中断");
        }
    }

    private void playbackLoop(InputStream input) {
        byte[] buffer = new byte[FRAME_BYTES];
        int filled = 0;
        try {
            while (running) {
                int read = input.read(buffer, filled, buffer.length - filled);
                if (read < 0) break;
                filled += read;
                if (filled < buffer.length) continue;
                player.write(buffer, 0, buffer.length, AudioTrack.WRITE_BLOCKING);
                filled = 0;
            }
        } catch (Exception error) {
            if (running) listener.onError("下行音频中断");
        }
    }

    public void setMuted(boolean value) {
        muted = value;
    }

    public boolean isMuted() {
        return muted;
    }

    public void setSpeaker(boolean value) {
        speaker = value;
        if (audioManager != null) audioManager.setSpeakerphoneOn(value);
    }

    public boolean isSpeaker() {
        return speaker;
    }

    public synchronized void stop() {
        running = false;
        try {
            if (socket != null) socket.close();
        } catch (IOException ignored) {}
        socket = null;
        output = null;
        if (recorder != null) {
            try {
                if (recorder.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                    recorder.stop();
                }
            } catch (RuntimeException ignored) {}
            recorder.release();
            recorder = null;
        }
        if (player != null) {
            try {
                if (player.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) player.stop();
            } catch (RuntimeException ignored) {}
            player.release();
            player = null;
        }
        if (audioManager != null) {
            try {
                audioManager.setSpeakerphoneOn(false);
                audioManager.setMode(AudioManager.MODE_NORMAL);
                audioManager.abandonAudioFocus(focusListener);
            } catch (RuntimeException ignored) {}
            audioManager = null;
        }
        if (captureThread != null) captureThread.interrupt();
        if (playbackThread != null) playbackThread.interrupt();
        captureThread = null;
        playbackThread = null;
    }

    private static String nonce() {
        byte[] value = new byte[16];
        new SecureRandom().nextBytes(value);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }
}
