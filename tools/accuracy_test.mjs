// AI 일정 추출 정확도 측정: 앱과 같은 프롬프트(Extractor.kt의 buildPrompt)로 정답이 있는 메시지를 분석해 맞힌 비율을 낸다.
// 실행: node tools/accuracy_test.mjs   (local.properties의 GEMINI_API_KEY 사용)
import { readFileSync } from "node:fs";

const root = new URL("..", import.meta.url);
const key = readFileSync(new URL("local.properties", root), "utf8").match(/GEMINI_API_KEY=(.+)/)?.[1]?.trim();
if (!key) throw new Error("local.properties에 GEMINI_API_KEY가 없음");
const src = readFileSync(new URL("app/src/main/java/com/chatplan/ai/Extractor.kt", root), "utf8");
const template = src.match(/fun buildPrompt[\s\S]*?return """\n([\s\S]*?)""".trim\(\)/)[1];
const model = src.match(/MODEL = "(.+?)"/)[1];

const BASE = "2026-12-20 (일) 15:00"; // 기준 시각: 일요일 오후 3시
const prompt = (messages) => template
  .replace("$base", BASE)
  .replace(/\$\{messages\.joinToString[^\n]*\}/, messages.map((m) => `- ${m}`).join("\n"));

// [대화(마지막이 분석 대상), 정답] — 정답의 date/startTime/type만 비교한다. null이면 일정 없음.
const S = (date, startTime = null, type = "NEW") => ({ date, startTime, type });
const cases = [
  [["내일 오후 3시에 강남역에서 보자"], S("2026-12-21", "15:00")],
  [["금요일 저녁 7시 홍대 동아리 모임 있어요"], S("2026-12-25", "19:00")],
  [["모레 오전 10시 치과 예약했어"], S("2026-12-22", "10:00")],
  [["다음 주 화요일 2시 팀 회의 잡을게요"], S("2026-12-29", "14:00")],
  [["12/24 밤 11시까지 과제 제출"], S("2026-12-24", "23:00")],
  [["오늘 저녁 6시 반에 학교 앞 카페"], S("2026-12-20", "18:30")],
  [["1월 3일 오후 1시 가족 모임"], S("2027-01-03", "13:00")],
  [["수요일 점심 12시에 학식 먹자"], S("2026-12-23", "12:00")],
  [["내일 아침 9시 스터디"], S("2026-12-21", "09:00")],
  [["토요일에 영화 보러 가자"], S("2026-12-26", null)],
  [["크리스마스 이브 저녁 8시 파티!"], S("2026-12-24", "20:00")],
  [["다음 주 월요일 오후 4시 면접 일정 확정되었습니다"], S("2026-12-28", "16:00")],
  [["30일 오후 5시에 송년회 해요"], S("2026-12-30", "17:00")],
  [["내일 밤 10시 롤 ㄱㄱ"], S("2026-12-21", "22:00")],
  [["내일 저녁 7시에 밥 먹자", "미안 8시로 미루자"], S("2026-12-21", "20:00", "UPDATE")],
  [["금요일 3시 회의 맞죠?", "아 그 회의 취소됐어요"], S("2026-12-25", "15:00", "CANCEL")],
  [["모레 2시 약속", "혹시 모레 말고 목요일 같은 시간 괜찮아?"], S("2026-12-24", "14:00", "UPDATE")],
  [["ㅋㅋㅋ 오늘 진짜 웃기다"], null],
  [["어제 회의 수고 많으셨습니다"], null],
  [["밥 먹었어?"], null],
  [["다음에 시간 되면 한번 보자"], null],
  [["사진 보내줘~"], null],
  [["오늘 날씨 좋다"], null],
  [["회의록 공유드립니다. 확인 부탁드려요"], null],
];

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

// 무료 등급은 분당 요청 수 제한이 있어 429면 잠시 기다렸다 다시 보낸다
async function ask(messages, tries = 5) {
  await sleep(4500);
  const res = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`, {
    method: "POST",
    headers: { "Content-Type": "application/json", "x-goog-api-key": key },
    body: JSON.stringify({ contents: [{ parts: [{ text: prompt(messages) }] }], generationConfig: { responseMimeType: "application/json" } }),
  });
  if (res.status === 429 && tries > 0) {
    await sleep(30_000);
    return ask(messages, tries - 1);
  }
  if (!res.ok) throw new Error(`Gemini ${res.status}: ${(await res.text()).slice(0, 200)}`);
  const text = (await res.json()).candidates?.[0]?.content?.parts?.[0]?.text ?? "";
  return JSON.parse(text.slice(text.indexOf("{"), text.lastIndexOf("}") + 1));
}

let ok = 0;
for (const [messages, want] of cases) {
  const got = await ask(messages);
  // 앱의 parseExtracted와 같이 날짜가 없으면 일정 없음으로 본다
  const t = (v) => (v && v !== "null" ? v.padStart(5, "0") : null);
  const has = got.hasSchedule === true && /^\d{4}-\d{2}-\d{2}$/.test(got.date ?? "");
  const pass = want === null
    ? !has
    : has && got.date === want.date && t(got.startTime) === t(want.startTime) && (got.type ?? "NEW") === want.type;
  if (pass) ok++;
  console.log(`${pass ? "O" : "X"} | ${messages.at(-1)} | 정답 ${want ? `${want.date} ${want.startTime ?? "종일"} ${want.type}` : "일정 없음"} | AI ${has ? `${got.date} ${got.startTime ?? "종일"} ${got.type ?? "NEW"}` : "일정 없음"}`);
}
console.log(`\n정확도: ${ok}/${cases.length} = ${((ok / cases.length) * 100).toFixed(1)}%`);
