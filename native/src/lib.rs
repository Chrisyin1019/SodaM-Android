use libresoda::soda::{download, lyric, signature::HttpSignature, track};
use libresoda::{Soda, Song};
use serde_json::{json, Value};
use std::ffi::{c_char, CString};
use std::sync::Arc;

mod defaults {
    include!("../../.work/guest.rs");
}

fn song_json(s: &Song) -> Value {
    json!({"id":s.id, "title":s.name, "artist":s.artist, "cover":s.cover, "seconds":s.duration})
}

fn is_id(id: &str) -> bool {
    (10..=24).contains(&id.len()) && id.bytes().all(|b| b.is_ascii_digit())
}

fn request(op: i32, input: &str) -> Result<Value, &'static str> {
    let guest = Soda::new("");
    let query = input.trim();
    if op == 1 {
        if query.is_empty() || query.chars().count() > 100 {
            return Err("query");
        }
        // This anonymous instance never shares a Cookie or receives a playback URL.
        if !defaults::DEFAULT_SIGNER_URL.starts_with("https://") {
            return Err("search");
        }
        let service = HttpSignature::new(defaults::DEFAULT_SIGNER_URL)
            .with_token(defaults::DEFAULT_SIGNER_TOKEN)
            .timeout_ms(10000);
        guest.set_signature_provider(Arc::new(service));
        let tracks = guest.search(query).map_err(|_| "search")?;
        let items: Vec<Value> = tracks
            .iter()
            .filter(|s| is_id(&s.id))
            .map(song_json)
            .collect();
        return Ok(json!({"tracks":items}));
    }
    if !is_id(query) {
        return Err("invalid");
    }
    // Use the public guest response for metadata, stream entitlement and lyrics together.
    let data = track::fetch_web_track_v2(&guest, query).map_err(|_| "detail")?;
    let primary = data.primary_track();
    if primary.id != query {
        return Err("detail");
    }
    let song = track::build_song_from_track(&primary);
    let mut r = song_json(&song);
    if op == 2 {
        let info = download::resolve_download_info(&guest, query, Some(&data))
            .map_err(|_| "unavailable")?;
        if !info.play_auth.is_empty() || !info.url.starts_with("https://") {
            return Err("restricted");
        }
        // An allowed stream can still be a preview or require a membership for downloads.
        let rights = &primary.label_info;
        let policy = rights.quality_map.get(&info.quality).and_then(|q| q.download_detail.as_ref());
        let locked = rights.only_vip_download || rights.only_vip_playable
            || rights.quality_only_vip_can_download.contains(&info.quality)
            || policy.map(|q| q.need_vip || q.need_purchase).unwrap_or_else(|| {
                rights.quality_map.values().any(|v| v.download_detail.as_ref()
                    .is_some_and(|d| d.need_vip || d.need_purchase))
            });
        r["offline"] = json!(!info.is_preview && !locked);
        r["url"] = json!(info.url);
        r["preview"] = json!(info.is_preview);
        r["lyrics"] = json!(lyric::parse_soda_lyric(&data.lyric.content));
    }
    Ok(r)
}

/// # Safety
/// The JNI shim supplies a valid byte slice and releases the result once via soda_free.
#[no_mangle]
pub unsafe extern "C" fn soda_call(op: i32, ptr: *const u8, n: usize) -> *mut c_char {
    let body = std::panic::catch_unwind(|| {
        let bytes = std::slice::from_raw_parts(ptr, n);
        let result = std::str::from_utf8(bytes)
            .map_err(|_| "invalid")
            .and_then(|s| request(op, s));
        result
            .unwrap_or_else(|error| json!({"error":error}))
            .to_string()
    })
    .unwrap_or_else(|_| r#"{"error":"unexpected"}"#.into());
    CString::new(body)
        .map(CString::into_raw)
        .unwrap_or(std::ptr::null_mut())
}

/// # Safety
/// Only pass the non-null pointer returned by soda_call and only once.
#[no_mangle]
pub unsafe extern "C" fn soda_free(ptr: *mut c_char) {
    drop(CString::from_raw(ptr));
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn rejects_untrusted_input_before_network() {
        assert!(request(2, "https://example.com/1234567890").is_err());
        assert!(request(2, "\u{0}").is_err());
        assert!(request(1, &"字".repeat(101)).is_err());
        assert!(request(1, "  ").is_err());
    }
    #[test]
    fn shapes_unicode_song_without_internal_data() {
        let s = Song {
            name: "月光🎵".into(),
            url: "private".into(),
            ..Default::default()
        };
        assert_eq!(song_json(&s)["title"], "月光🎵");
        assert!(song_json(&s).get("url").is_none());
    }
}
