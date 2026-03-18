export function formatDateTime(value: string) {
  return new Intl.DateTimeFormat("ko-KR", {
    dateStyle: "medium",
    timeStyle: "short"
  }).format(new Date(value));
}

export function formatPrice(value: number) {
  return new Intl.NumberFormat("ko-KR").format(value);
}
