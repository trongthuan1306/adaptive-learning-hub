export type DateFilter = "ALL" | "TODAY" | "WEEK" | "MONTH" | "CUSTOM";

export function matchesCreatedDate(
  createdAt: string,
  filter: DateFilter,
  customFrom: string,
  customTo: string,
) {
  if (filter === "ALL") return true;
  const created = new Date(createdAt);
  const now = new Date();
  let from: Date;
  let to = new Date(now);

  if (filter === "TODAY") {
    from = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  } else if (filter === "WEEK") {
    const day = (now.getDay() + 6) % 7;
    from = new Date(now.getFullYear(), now.getMonth(), now.getDate() - day);
  } else if (filter === "MONTH") {
    from = new Date(now.getFullYear(), now.getMonth(), 1);
  } else {
    if (!customFrom && !customTo) return true;
    from = customFrom ? new Date(`${customFrom}T00:00:00`) : new Date(0);
    to = customTo
      ? new Date(`${customTo}T23:59:59.999`)
      : new Date(8640000000000000);
  }
  return created >= from && created <= to;
}

export function normalizeSearch(value: string) {
  return value.trim().toLocaleLowerCase("vi");
}
