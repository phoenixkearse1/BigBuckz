import { requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";

requireSession();
initializeLayout();
