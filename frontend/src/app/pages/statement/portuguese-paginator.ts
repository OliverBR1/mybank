import { Injectable } from '@angular/core';
import { MatPaginatorIntl } from '@angular/material/paginator';

@Injectable()
export class PortuguesePaginator extends MatPaginatorIntl {
  override nextPageLabel = 'Próxima página';
  override previousPageLabel = 'Página anterior';

  override getRangeLabel = (page: number, pageSize: number, length: number): string => {
    if (length === 0) {
      return '0 de 0';
    }
    const first = page * pageSize + 1;
    return `${first} – ${Math.min(first + pageSize - 1, length)} de ${length}`;
  };
}
