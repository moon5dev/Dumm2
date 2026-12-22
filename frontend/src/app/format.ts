// 서버 시각(UTC)을 한국 시간으로 보여 준다. 예: 2026. 12. 22. 오후 9:02
const timeFormat = new Intl.DateTimeFormat("ko-KR", {
  dateStyle: "medium",
  timeStyle: "short",
  timeZone: "Asia/Seoul",
});

export function formatTime(iso: string | null) {
  return iso ? timeFormat.format(new Date(iso)) : "-";
}
