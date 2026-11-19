/**
 * Posting reference identifies the originating journal, NOT an account number.
 * A stable journal ID is the reference used by the existing backend and links.
 */
export function journalReference(id) {
  const value = String(id ?? "");
  if (!/^[1-9][0-9]*$/.test(value)) return "—";
  return "JE-" + value.padStart(4, "0");
}
