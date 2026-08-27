import { Component, input } from '@angular/core';

/** Rangées de remplacement pendant le chargement d'un tableau. */
@Component({
  selector: 'app-skeleton-rows',
  template: `
    @for (row of rows(); track $index) {
      <div class="row" aria-hidden="true">
        <span class="skeleton" style="height:0.9rem;width:35%"></span>
        <span class="skeleton" style="height:0.9rem;width:20%"></span>
        <span class="skeleton" style="height:0.9rem;width:15%"></span>
      </div>
    }
  `,
  styles: `
    .row { display: flex; gap: 1rem; align-items: center; padding: 0.95rem 1rem; border-bottom: 1px solid var(--border); }
    .row:last-child { border-bottom: none; }
  `,
})
export class SkeletonRowsComponent {
  readonly count = input(4);
  rows() {
    return Array.from({ length: this.count() });
  }
}
