// 词汇侧栏筛选菜单中的勾选项。
export function FilterCheck({ label, checked, onChange }: { label: string; checked: boolean; onChange: (value: boolean) => void }) {
    return (
        <label className="filter-check" role="menuitemcheckbox" aria-checked={checked}>
            <input type="checkbox" checked={checked} onChange={event => onChange(event.target.checked)} />
            <span>{label}</span>
        </label>
    );
}
