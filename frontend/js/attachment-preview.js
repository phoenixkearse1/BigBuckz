/** In-browser preview of authenticated attachment blobs. Never interpret HTML or Office files. */
export async function previewAttachment(fetchBlob) {
  const tab = window.open("about:blank", "_blank");
  if (!tab) throw new Error("Please allow pop-ups to preview attachments.");
  try {
    const result = await fetchBlob();
    const type = String(result.contentType || result.blob?.type || "").split(";")[0].toLowerCase();
    const safe = type === "application/pdf" || type === "image/jpeg" ||
      type === "image/png" || type === "text/plain" || type === "text/csv";
    if (!safe) throw new Error("This document type cannot be previewed safely in the browser. Use Download.");
    const url = URL.createObjectURL(new Blob([result.blob], {type}));
    tab.location.replace(url);
    setTimeout(() => URL.revokeObjectURL(url),120000);
  } catch(error) { if (!tab.closed) tab.close(); throw error; }
}
