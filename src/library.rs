use serde::{Deserialize, Serialize};

#[derive(Clone, Debug, Deserialize, Serialize, PartialEq, Eq)]
pub struct Song {
    pub id: i64,
    pub title: String,
    pub artist: String,
    pub album: String,
    #[serde(default)]
    pub album_id: i64,
    #[serde(default)]
    pub folder: String,
    #[serde(default)]
    pub date_added: i64,
    #[serde(default)]
    pub duration_ms: i64,
    #[serde(default)]
    pub media_uri: Option<String>,
}

pub fn parse_library(json: &str) -> Result<Vec<Song>, serde_json::Error> {
    serde_json::from_str(json)
}

pub fn filter_songs(songs: &[Song], query: &str) -> Vec<Song> {
    let query = query.trim().to_lowercase();
    if query.is_empty() {
        return songs.to_vec();
    }
    songs
        .iter()
        .filter(|song| {
            song.title.to_lowercase().contains(&query)
                || song.artist.to_lowercase().contains(&query)
                || song.album.to_lowercase().contains(&query)
                || song.folder.to_lowercase().contains(&query)
        })
        .cloned()
        .collect()
}

pub fn format_time(milliseconds: i64) -> String {
    let total_seconds = milliseconds.max(0) / 1000;
    let hours = total_seconds / 3600;
    let minutes = (total_seconds % 3600) / 60;
    let seconds = total_seconds % 60;
    if hours > 0 {
        format!("{hours}:{minutes:02}:{seconds:02}")
    } else {
        format!("{minutes}:{seconds:02}")
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn filters_library_case_insensitively_across_metadata() {
        let songs = vec![
            Song {
                id: 1,
                title: "Rain".into(),
                artist: "Example".into(),
                album: "Night".into(),
                album_id: 0,
                folder: "/Music".into(),
                date_added: 0,
                duration_ms: 0,
                media_uri: None,
            },
            Song {
                id: 2,
                title: "Sun".into(),
                artist: "Another".into(),
                album: "Day".into(),
                album_id: 0,
                folder: "/Music/Live".into(),
                date_added: 0,
                duration_ms: 0,
                media_uri: None,
            },
        ];

        assert_eq!(filter_songs(&songs, "EXAMPLE")[0].id, 1);
        assert_eq!(filter_songs(&songs, "live")[0].id, 2);
        assert_eq!(filter_songs(&songs, "").len(), 2);
    }

    #[test]
    fn formats_elapsed_time_with_hours_when_needed() {
        assert_eq!(format_time(65_000), "1:05");
        assert_eq!(format_time(3_661_000), "1:01:01");
        assert_eq!(format_time(-1), "0:00");
    }

    #[test]
    fn parses_media_store_records_and_preserves_video_uris() {
        let songs = parse_library(
            r#"[{"id":4611686018427387905,"title":"Track","artist":"Artist","album":"Album","duration_ms":90000,"media_uri":"content://media/external/video/media/1"}]"#,
        )
        .unwrap();

        assert_eq!(songs[0].id, 4_611_686_018_427_387_905);
        assert_eq!(
            songs[0].media_uri.as_deref(),
            Some("content://media/external/video/media/1")
        );
    }
}
