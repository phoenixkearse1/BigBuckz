const collator = new Intl.Collator(undefined, { numeric: true, sensitivity: "base" });

function sortableValue(cell) {
	const explicit = cell?.dataset.sortValue;
	if (explicit != null) return explicit;
	return cell?.textContent?.trim() ?? "";
}

function comparable(value) {
	const text = String(value ?? "").trim();
	if (!text || text === "—") return { empty: true, value: "" };
	const numeric = Number(text.replace(/[$,%]/g, "").replaceAll(",", ""));
	if (Number.isFinite(numeric) && /[0-9]/.test(text)) return { empty: false, value: numeric, numeric: true };
	const timestamp = Date.parse(text);
	if (Number.isFinite(timestamp) && /[-/]/.test(text)) return { empty: false, value: timestamp, numeric: true };
	return { empty: false, value: text, numeric: false };
}

export function initializeSortableTable(table) {
	if (!table?.tHead || !table.tBodies.length) return { refresh() {} };
	const tbody = table.tBodies[0];
	const headers = [...table.tHead.rows[0].cells];
	let state = { column: -1, direction: "" };

	function updateHeaders() {
		headers.forEach((header, index) => {
			if (header.dataset.noSort != null) return;
			header.classList.add("sortable-table-header");
			header.tabIndex = 0;
			header.setAttribute("aria-sort",
				state.column === index
					? state.direction === "asc" ? "ascending" : state.direction === "desc" ? "descending" : "none"
					: "none");
			header.dataset.sortDirection = state.column === index ? state.direction : "";
			if (!header.title) header.title = `Sort by ${header.textContent.trim()}`;
		});
	}

	function captureNaturalOrder() {
		[...tbody.rows].forEach((row, index) => {
			if (!row.dataset.sortIndex) row.dataset.sortIndex = String(index + 1);
		});
	}

	function sort(column, direction) {
		captureNaturalOrder();
		const rows = [...tbody.rows].filter(row => !row.querySelector(".empty-state"));
		if (!direction) {
			rows.sort((left, right) => Number(left.dataset.sortIndex) - Number(right.dataset.sortIndex));
		}
		else {
			rows.sort((left, right) => {
				const a = comparable(sortableValue(left.cells[column]));
				const b = comparable(sortableValue(right.cells[column]));
				if (a.empty !== b.empty) return a.empty ? 1 : -1;
				let result;
				if (a.numeric && b.numeric) result = a.value - b.value;
				else result = collator.compare(String(a.value), String(b.value));
				return direction === "desc" ? -result : result;
			});
		}
		rows.forEach(row => tbody.append(row));
	}

	function activate(column) {
		if (headers[column].dataset.noSort != null) return;
		if (state.column !== column) state = { column, direction: "asc" };
		else if (state.direction === "asc") state.direction = "desc";
		else if (state.direction === "desc") state.direction = "";
		else state.direction = "asc";
		sort(column, state.direction);
		updateHeaders();
	}

	headers.forEach((header, column) => {
		if (header.dataset.noSort != null) return;
		header.addEventListener("click", () => activate(column));
		header.addEventListener("keydown", event => {
			if (event.key !== "Enter" && event.key !== " ") return;
			event.preventDefault();
			activate(column);
		});
	});

	updateHeaders();
	return {
		refresh() {
			state = { column: -1, direction: "" };
			[...tbody.rows].forEach((row, index) => {
				row.dataset.sortIndex = String(index + 1);
			});
			updateHeaders();
		}
	};
}
