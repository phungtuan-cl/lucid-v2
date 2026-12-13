mod library;

slint::include_modules!();

#[cfg(target_os = "android")]
mod android {
    use crate::MainWindow;
    use crate::library::{Song as Track, filter_songs, format_time, parse_library};
    use jni::{
        JavaVM,
        objects::{GlobalRef, JClass, JString, JValue},
        sys::jint,
    };
    use serde::Deserialize;
    use slint::{ComponentHandle, ModelRc, VecModel};
    use std::sync::{Arc, Mutex};
    use std::thread;
    use std::time::Duration;

    #[derive(Clone, Debug, Default, Deserialize)]
    struct PlaybackSnapshot {
        #[serde(default)]
        title: String,
        #[serde(default)]
        artist: String,
        #[serde(default)]
        duration_ms: i64,
        #[serde(default)]
        position_ms: i64,
        #[serde(default)]
        playing: bool,
    }

    fn ui_song(song: &Track) -> super::Song {
        super::Song {
            id: song.id.to_string().into(),
            title: song.title.clone().into(),
            artist: song.artist.clone().into(),
            album: song.album.clone().into(),
            duration: format_time(song.duration_ms).into(),
        }
    }

    fn set_songs(window: &super::MainWindow, songs: &[Track]) {
        window.set_songs(ModelRc::new(VecModel::from(
            songs.iter().map(ui_song).collect::<Vec<_>>(),
        )));
    }

    struct PlatformBridge {
        vm: JavaVM,
        activity: GlobalRef,
        bridge_class: GlobalRef,
    }

    impl PlatformBridge {
        fn new(app: &slint::android::AndroidApp) -> Result<Self, String> {
            let vm = unsafe { JavaVM::from_raw(app.vm_as_ptr().cast()) }
                .map_err(|error| error.to_string())?;
            let mut env = vm
                .attach_current_thread()
                .map_err(|error| error.to_string())?;
            let activity = unsafe { jni::objects::JObject::from_raw(app.activity_as_ptr().cast()) };
            let class_loader = env
                .call_method(
                    &activity,
                    "getClassLoader",
                    "()Ljava/lang/ClassLoader;",
                    &[],
                )
                .map_err(|error| error.to_string())?
                .l()
                .map_err(|error| error.to_string())?;
            let class_name = env
                .new_string("com.lucid.player.PlatformBridge")
                .map_err(|error| error.to_string())?;
            let bridge_class = env
                .call_method(
                    class_loader,
                    "loadClass",
                    "(Ljava/lang/String;)Ljava/lang/Class;",
                    &[JValue::Object(&class_name)],
                )
                .map_err(|error| error.to_string())?
                .l()
                .map_err(|error| error.to_string())?;
            let bridge_class = env
                .new_global_ref(bridge_class)
                .map_err(|error| error.to_string())?;
            let activity = env
                .new_global_ref(activity)
                .map_err(|error| error.to_string())?;
            drop(env);
            Ok(Self {
                vm,
                activity,
                bridge_class,
            })
        }

        fn string_call(
            &self,
            method: &str,
            signature: &str,
            args: &[JValue],
        ) -> Result<String, String> {
            let mut env = self
                .vm
                .attach_current_thread()
                .map_err(|error| error.to_string())?;
            let class = env
                .new_local_ref(self.bridge_class.as_obj())
                .map_err(|error| error.to_string())?;
            let value = env
                .call_static_method(JClass::from(class), method, signature, args)
                .map_err(|error| error.to_string())?
                .l()
                .map_err(|error| error.to_string())?;
            let value = JString::from(value);
            env.get_string(&value)
                .map(|value| value.to_string_lossy().into_owned())
                .map_err(|error| error.to_string())
        }

        fn scan_audio(&self) -> Result<String, String> {
            self.string_call(
                "scanAudio",
                "(Landroid/content/Context;)Ljava/lang/String;",
                &[JValue::Object(self.activity.as_obj())],
            )
        }

        fn playback_snapshot(&self) -> Result<String, String> {
            self.string_call(
                "playbackSnapshot",
                "(Landroid/content/Context;)Ljava/lang/String;",
                &[JValue::Object(self.activity.as_obj())],
            )
        }

        fn request_access(&self) -> Result<(), String> {
            let mut env = self
                .vm
                .attach_current_thread()
                .map_err(|error| error.to_string())?;
            let class = env
                .new_local_ref(self.bridge_class.as_obj())
                .map_err(|error| error.to_string())?;
            env.call_static_method(
                JClass::from(class),
                "requestMediaPermission",
                "(Landroid/app/Activity;)V",
                &[JValue::Object(self.activity.as_obj())],
            )
            .map(|_| ())
            .map_err(|error| error.to_string())
        }

        fn play(&self, songs: &[Track], index: jint) -> Result<(), String> {
            let json = serde_json::to_string(songs).map_err(|error| error.to_string())?;
            let mut env = self
                .vm
                .attach_current_thread()
                .map_err(|error| error.to_string())?;
            let json = env.new_string(json).map_err(|error| error.to_string())?;
            let class = env
                .new_local_ref(self.bridge_class.as_obj())
                .map_err(|error| error.to_string())?;
            env.call_static_method(
                JClass::from(class),
                "play",
                "(Landroid/content/Context;Ljava/lang/String;I)V",
                &[
                    JValue::Object(self.activity.as_obj()),
                    JValue::Object(&json),
                    JValue::Int(index),
                ],
            )
            .map(|_| ())
            .map_err(|error| error.to_string())
        }

        fn action(&self, action: &str, position_ms: i64) -> Result<(), String> {
            let mut env = self
                .vm
                .attach_current_thread()
                .map_err(|error| error.to_string())?;
            let action = env.new_string(action).map_err(|error| error.to_string())?;
            let class = env
                .new_local_ref(self.bridge_class.as_obj())
                .map_err(|error| error.to_string())?;
            env.call_static_method(
                JClass::from(class),
                "playbackAction",
                "(Landroid/content/Context;Ljava/lang/String;J)V",
                &[
                    JValue::Object(self.activity.as_obj()),
                    JValue::Object(&action),
                    JValue::Long(position_ms),
                ],
            )
            .map(|_| ())
            .map_err(|error| error.to_string())
        }
    }

    fn refresh_library(
        window: &MainWindow,
        platform: Arc<PlatformBridge>,
        all_songs: Arc<Mutex<Vec<Track>>>,
    ) {
        window.set_status("Đang quét thư viện...".into());
        let window = window.as_weak();
        thread::spawn(move || {
            let result = platform
                .scan_audio()
                .and_then(|json| parse_library(&json).map_err(|error| error.to_string()));
            let update = move || {
                let Some(window) = window.upgrade() else {
                    return;
                };
                match result {
                    Ok(songs) => match all_songs.lock() {
                        Ok(mut stored) => {
                            let count = songs.len();
                            *stored = songs.clone();
                            set_songs(&window, &songs);
                            window.set_status(format!("{count} bài hát").into());
                        }
                        Err(error) => {
                            window.set_status(format!("Lỗi lưu thư viện: {error}").into());
                        }
                    },
                    Err(error) => {
                        window.set_status(format!("Không thể đọc thư viện: {error}").into());
                    }
                }
            };
            if let Err(error) = slint::invoke_from_event_loop(update) {
                eprintln!("Failed to update library UI: {error}");
            }
        });
    }

    #[unsafe(no_mangle)]
    pub fn android_main(app: slint::android::AndroidApp) {
        slint::android::init(app.clone()).expect("failed to initialize Slint Android backend");
        let platform = match PlatformBridge::new(&app) {
            Ok(platform) => Arc::new(platform),
            Err(error) => {
                eprintln!("Android bridge initialization failed: {error}");
                return;
            }
        };
        let window = MainWindow::new().expect("failed to create main window");
        let all_songs = Arc::new(Mutex::new(Vec::<Track>::new()));
        refresh_library(&window, Arc::clone(&platform), Arc::clone(&all_songs));

        let weak = window.as_weak();
        let platform_for_permission = Arc::clone(&platform);
        window.on_request_access(move || {
            if let Err(error) = platform_for_permission.request_access() {
                if let Some(window) = weak.upgrade() {
                    window.set_status(format!("Không thể yêu cầu quyền: {error}").into());
                }
            }
        });

        let weak = window.as_weak();
        let platform_for_refresh = Arc::clone(&platform);
        let songs_for_refresh = Arc::clone(&all_songs);
        window.on_refresh_library(move || {
            if let Some(window) = weak.upgrade() {
                refresh_library(
                    &window,
                    Arc::clone(&platform_for_refresh),
                    Arc::clone(&songs_for_refresh),
                );
            }
        });

        let weak = window.as_weak();
        let songs_for_search = Arc::clone(&all_songs);
        window.on_search_requested(move |query| {
            if let (Some(window), Ok(songs)) = (weak.upgrade(), songs_for_search.lock()) {
                set_songs(&window, &filter_songs(&songs, &query));
            }
        });

        let weak = window.as_weak();
        let platform_for_play = Arc::clone(&platform);
        let songs_for_play = Arc::clone(&all_songs);
        window.on_play_song(move |index| {
            if let (Some(window), Ok(songs)) = (weak.upgrade(), songs_for_play.lock()) {
                let visible = filter_songs(&songs, &window.get_query());
                if let Err(error) = platform_for_play.play(&visible, index) {
                    window.set_status(format!("Không thể phát bài hát: {error}").into());
                }
            }
        });

        let weak = window.as_weak();
        let platform_for_action = Arc::clone(&platform);
        window.on_playback_action(move |action| {
            if let Err(error) = platform_for_action.action(&action, 0) {
                if let Some(window) = weak.upgrade() {
                    window.set_status(format!("Lỗi điều khiển phát nhạc: {error}").into());
                }
            }
        });

        let weak = window.as_weak();
        let platform_for_seek = Arc::clone(&platform);
        let snapshot = Arc::new(Mutex::new(PlaybackSnapshot::default()));
        let snapshot_for_seek = Arc::clone(&snapshot);
        window.on_seek_requested(move |value| {
            let duration = snapshot_for_seek
                .lock()
                .map(|snapshot| snapshot.duration_ms);
            let duration = match duration {
                Ok(duration) => duration,
                Err(error) => {
                    if let Some(window) = weak.upgrade() {
                        window.set_status(format!("Lỗi trạng thái phát nhạc: {error}").into());
                    }
                    return;
                }
            };
            let position = (f64::from(value).clamp(0.0, 1.0) * duration as f64) as i64;
            if let Err(error) = platform_for_seek.action("seek", position) {
                if let Some(window) = weak.upgrade() {
                    window.set_status(format!("Không thể tua bài hát: {error}").into());
                }
            }
        });

        let weak = window.as_weak();
        let platform_for_timer = Arc::clone(&platform);
        let snapshot_for_timer = Arc::clone(&snapshot);
        let _timer = slint::Timer::default();
        _timer.start(
            slint::TimerMode::Repeated,
            Duration::from_secs(1),
            move || {
                let state = platform_for_timer.playback_snapshot().and_then(|json| {
                    serde_json::from_str::<PlaybackSnapshot>(&json).map_err(|e| e.to_string())
                });
                let Ok(state) = state else {
                    return;
                };
                let Ok(mut snapshot) = snapshot_for_timer.lock() else {
                    eprintln!("Playback snapshot lock is poisoned");
                    return;
                };
                *snapshot = state.clone();
                drop(snapshot);
                if let Some(window) = weak.upgrade() {
                    window.set_current_title(state.title.into());
                    window.set_current_artist(state.artist.into());
                    window.set_elapsed(format_time(state.position_ms).into());
                    window.set_duration(format_time(state.duration_ms).into());
                    window.set_playing(state.playing);
                    window.set_progress(if state.duration_ms > 0 {
                        (state.position_ms as f32 / state.duration_ms as f32).clamp(0.0, 1.0)
                    } else {
                        0.0
                    });
                }
            },
        );

        if let Err(error) = window.run() {
            eprintln!("Slint window failed: {error}");
        }
    }
}
