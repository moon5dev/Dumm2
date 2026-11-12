// FormData.get은 파일 입력이면 File을, 없는 이름이면 null을 돌려준다.
// String()으로 감싸면 "[object File]"이나 "null"이 그대로 서버로 가므로 문자열만 꺼낸다.
export function formText(form: FormData, name: string): string {
  const value = form.get(name);
  return typeof value === 'string' ? value : '';
}
