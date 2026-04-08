document.addEventListener("DOMContentLoaded", () => {
    document.querySelectorAll("[data-category-select]").forEach((select) => {
        const form = select.closest("form");
        const wrap = form ? form.querySelector("[data-custom-category-wrap]") : null;
        const customInput = wrap ? wrap.querySelector("input") : null;
        if (!wrap || !customInput) {
            return;
        }

        const syncVisibility = () => {
            const showCustom = select.value === "OTHER" || customInput.value.trim().length > 0;
            wrap.style.display = showCustom ? "block" : "none";
        };

        select.addEventListener("change", syncVisibility);
        syncVisibility();
    });
});
