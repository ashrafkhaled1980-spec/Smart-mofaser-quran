import os
import subprocess
import sys

def synthesize():
    os.makedirs("/tmp/edge_tts", exist_ok=True)
    os.chdir("/tmp/edge_tts")
    if not os.path.exists("drm.py"):
        subprocess.run(["curl", "-s", "-o", "drm.py", "https://raw.githubusercontent.com/rany2/edge-tts/master/src/edge_tts/drm.py"])
    if not os.path.exists("constants.py"):
        subprocess.run(["curl", "-s", "-o", "constants.py", "https://raw.githubusercontent.com/rany2/edge-tts/master/src/edge_tts/constants.py"])
    if not os.path.exists("exceptions.py"):
        subprocess.run(["curl", "-s", "-o", "exceptions.py", "https://raw.githubusercontent.com/rany2/edge-tts/master/src/edge_tts/exceptions.py"])

    # We can use edge-tts via pip or python script if edge-tts package is installed or pip install edge-tts
    subprocess.run([sys.executable, "-m", "pip", "install", "edge-tts", "aiohttp"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)

    phrases = {
        "tafsir_muyassar_sample.mp3": "نخصك وحدك بالعبادة والطاعة، ونخصك وحدك بطلب العون على عبادتك وفي كل أمورنا، ولا نرجو غيرك.",
        "pre_prayer_fajr.mp3": "اقتربت صلاة الفجر",
        "pre_prayer_sunrise.mp3": "اقترب وقت الشروق",
        "pre_prayer_dhuhr.mp3": "اقتربت صلاة الظهر",
        "pre_prayer_asr.mp3": "اقتربت صلاة العصر",
        "pre_prayer_maghrib.mp3": "اقتربت صلاة المغرب",
        "pre_prayer_isha.mp3": "اقتربت صلاة العشاء",
        "pre_prayer_human.mp3": "اقترب وقت الصلاة",
        "morning_adhkar_human.mp3": "أصبحنا وأصبح الملك لله، والحمد لله لا إله إلا الله وحده لا شريك له",
        "evening_adhkar_human.mp3": "أمسينا وأمسى الملك لله، والحمد لله لا إله إلا الله وحده لا شريك له"
    }

    for filename, text in phrases.items():
        out_path = f"/app/src/main/res/raw/{filename}"
        cmd = ["edge-tts", "--voice", "ar-SA-HamedNeural", "--rate=-8%", "--text", text, "--write-media", out_path]
        res = subprocess.run(cmd, capture_output=True, text=True)
        if res.returncode == 0 and os.path.exists(out_path):
            print(f"Synthesized {filename}: {os.path.getsize(out_path)} bytes")
        else:
            print(f"Failed {filename}: {res.stderr}")

if __name__ == "__main__":
    synthesize()
