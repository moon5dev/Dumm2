import { useState } from 'react';
import {
  flexRender,
  getCoreRowModel,
  useReactTable,
  type ColumnDef,
  type ColumnSort,
  type SortingState,
  type Table,
} from '@tanstack/react-table';
import { useQuery } from '../api';

const PAGE_SIZE = 20;
const EMPTY_ROWS: never[] = [];

export function MesGrid<T>({
  table,
  label,
  emptyLabel,
  pending,
  error,
}: {
  table: Table<T>;
  label: string;
  emptyLabel: string;
  pending?: boolean;
  error?: string;
}) {
  const rows = table.getRowModel().rows;
  const message = pending ? '목록을 불러오는 중입니다.' : (error ?? emptyLabel);
  return (
    <div className="table-scroll" role="region" aria-label={label} tabIndex={0}>
      <table className="mes-grid" aria-label={label} aria-busy={pending || undefined}>
        <thead>
          {table.getHeaderGroups().map((group) => (
            <tr key={group.id}>
              {group.headers.map((header) => {
                const direction = header.column.getIsSorted();
                const title = flexRender(header.column.columnDef.header, header.getContext());
                return (
                  <th
                    key={header.id}
                    scope="col"
                    aria-sort={
                      direction ? (direction === 'asc' ? 'ascending' : 'descending') : undefined
                    }
                  >
                    {header.column.getCanSort() ? (
                      <button
                        type="button"
                        className="grid-sort"
                        onClick={header.column.getToggleSortingHandler()}
                      >
                        {title}
                        <span aria-hidden="true">
                          {direction ? (direction === 'asc' ? '↑' : '↓') : '↕'}
                        </span>
                      </button>
                    ) : (
                      title
                    )}
                  </th>
                );
              })}
            </tr>
          ))}
        </thead>
        <tbody>
          {rows.length && !pending && !error ? (
            rows.map((row) => (
              <tr key={row.id}>
                {row.getVisibleCells().map((cell) => (
                  <td key={cell.id}>{flexRender(cell.column.columnDef.cell, cell.getContext())}</td>
                ))}
              </tr>
            ))
          ) : (
            <tr>
              <td colSpan={table.getVisibleLeafColumns().length}>
                <p className={error ? 'error' : 'muted'} role={error ? 'alert' : 'status'}>
                  {message}
                </p>
              </td>
            </tr>
          )}
        </tbody>
      </table>
    </div>
  );
}

export function ServerMesGrid<T>({
  endpoint,
  filters,
  columns,
  initialSort,
  getRowId,
  label,
  refreshable,
}: {
  endpoint: string;
  filters: Record<string, string>;
  columns: ColumnDef<T>[];
  initialSort: ColumnSort;
  getRowId: (row: T) => string;
  label: string;
  refreshable?: boolean;
}) {
  const [sorting, setSorting] = useState<SortingState>([initialSort]);
  const [pagination, setPagination] = useState({ pageIndex: 0, pageSize: PAGE_SIZE });
  const sort = sorting[0] ?? initialSort;
  const params = new URLSearchParams({
    ...filters,
    sort: sort.id,
    direction: sort.desc ? 'DESC' : 'ASC',
    page: String(pagination.pageIndex),
  });
  const { data, pending, error, refresh } = useQuery<{ items: T[]; hasMore: boolean }>(
    `${endpoint}?${params}`,
  );
  const table = useReactTable({
    data: !pending && data ? data.items : EMPTY_ROWS,
    columns,
    getRowId,
    getCoreRowModel: getCoreRowModel(),
    manualSorting: true,
    manualPagination: true,
    pageCount: -1,
    enableMultiSort: false,
    enableSortingRemoval: false,
    state: { sorting, pagination },
    onSortingChange: (updater) => {
      setSorting(updater);
      setPagination((previous) => ({ ...previous, pageIndex: 0 }));
    },
    onPaginationChange: setPagination,
  });

  return (
    <div className="stack">
      <MesGrid
        table={table}
        label={label}
        emptyLabel="조건에 맞는 작업지시가 없습니다."
        pending={pending}
        error={pending ? undefined : error}
      />
      <div className="actions grid-pagination" role="group" aria-label="작업지시 페이지 이동">
        <button
          className="secondary"
          type="button"
          disabled={!table.getCanPreviousPage() || pending}
          onClick={() => table.previousPage()}
        >
          이전
        </button>
        <span className="muted" aria-live="polite">
          {pagination.pageIndex + 1}쪽
        </span>
        <button
          className="secondary"
          type="button"
          disabled={pending || !data?.hasMore}
          onClick={() => table.nextPage()}
        >
          다음
        </button>
        {refreshable && (
          <button className="secondary" type="button" disabled={pending} onClick={refresh}>
            새로고침
          </button>
        )}
      </div>
    </div>
  );
}
