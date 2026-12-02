import { CommonModule } from '@angular/common';
import { Component, DestroyRef, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AccountMenuComponent } from '../components/account-menu.component';
import { AiDraftService } from '../services/ai-draft.service';
import { SocietyContextService } from '../services/society-context.service';
import { AiChatResponse, AiChefAdvice, AiDescriptionDraft, AiRecommendationResponse, AiSearchResponse, ApiService, Membership } from '../services/api.service';
import { AuthService } from '../services/auth.service';

type WorkspaceTab = 'discover' | 'search' | 'chat' | 'chef';

/** Society-scoped AI workspace; server results, not generated text, remain the source of marketplace facts. */
@Component({
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, AccountMenuComponent],
  template: `
    <main class="sc-page ai-workspace">
      <header class="sc-topbar">
        <a class="sc-brand" routerLink="/dashboard"><span class="sc-mark">SC</span><span>SocietyCrave</span></a>
        <nav aria-label="Main navigation"><a routerLink="/marketplace">Marketplace</a><a routerLink="/orders">My orders</a><app-account-menu /></nav>
      </header>
      <section class="ai-intro">
        <p class="sc-eyebrow">Your neighbourhood, made easier</p>
        <h1>SocietyCrave assistant</h1>
        <p>Discover meals, get help with orders, and make informed menu decisions. Suggestions never place orders or change account data.</p>
      </section>

      @if (membershipsLoading()) { <p class="sc-state" role="status">Loading your society memberships…</p> }
      @if (pageError()) { <p class="sc-state sc-state--error" role="alert">{{ pageError() }}</p> }
      @if (isResident()) {
        <label class="sc-field society-field" for="assistant-society">Society for meal discovery
          <select id="assistant-society" [ngModel]="societyId()" (ngModelChange)="selectSociety($event)" [disabled]="membershipsLoading() || busy()">
            <option value="">Choose an active society</option>
            @for (membership of memberships(); track membership.societyId) { <option [value]="membership.societyId">{{ membership.societyName }} · {{ membership.locality }}</option> }
          </select>
        </label>
      }

      <nav class="ai-tabs" aria-label="Assistant tools" role="tablist">
        <button role="tab" [attr.aria-selected]="tab() === 'discover'" (click)="tab.set('discover')">For you</button>
        <button role="tab" [attr.aria-selected]="tab() === 'search'" (click)="tab.set('search')">Describe a meal</button>
        <button role="tab" [attr.aria-selected]="tab() === 'chat'" (click)="tab.set('chat')">Ask SocietyCrave</button>
        @if (isChef()) { <button role="tab" [attr.aria-selected]="tab() === 'chef'" (click)="tab.set('chef')">Chef studio</button> }
      </nav>

      @if (tab() === 'discover') {
        <section class="sc-panel" role="tabpanel" aria-labelledby="discover-heading">
          <div class="section-head"><div><p class="sc-eyebrow">Available in your society</p><h2 id="discover-heading">A thoughtful shortlist</h2></div><span class="sc-source" *ngIf="recommendations()">{{ recommendations()!.source === 'AI' ? 'AI ranked' : 'Rule based' }}</span></div>
          <p>Choose preferences if you like. New residents can start without order history.</p>
          <label class="sc-field" for="dietary">Dietary preferences<input id="dietary" name="dietary" [(ngModel)]="dietary" maxlength="200" placeholder="Vegetarian, high protein, mild spice"></label>
          <div class="sc-grid two"><label class="sc-field" for="minimum">Minimum price (INR)<input id="minimum" type="number" min="0" step="1" [(ngModel)]="minimumRupees"></label><label class="sc-field" for="maximum">Maximum price (INR)<input id="maximum" type="number" min="0" step="1" [(ngModel)]="maximumRupees"></label></div>
          <button class="sc-button sc-button--primary" (click)="loadRecommendations()" [disabled]="busy() || !societyId()">{{ busy() && activeRequest() === 'recommend' ? 'Finding meals…' : 'Find meals for me' }}</button>
          @if (recommendationError()) { <p class="sc-state sc-state--error" role="alert">{{ recommendationError() }}</p> }
          @if (recommendations(); as result) {
            <p class="sc-note" role="status">{{ result.note }}</p>
            @if (!result.recommendations.length) { <p class="sc-empty">No in-stock meals match this society and range yet. Try a wider price range or open Marketplace.</p> }
            <div class="sc-grid cards">@for (meal of result.recommendations; track meal.id) { <article class="meal-card"><p class="sc-eyebrow">{{ meal.foodCategories || 'Home-cooked' }}</p><h3>{{ meal.title }}</h3><p>{{ meal.description }}</p><small>By {{ meal.chefName }} · {{ meal.availableQuantity }} available</small><strong>{{ meal.pricePaise / 100 | currency:'INR' }}</strong><a [routerLink]="['/marketplace']" [queryParams]="{societyId: societyId()}">View in Marketplace</a></article>}</div>
          }
        </section>
      }

      @if (tab() === 'search') {
        <section class="sc-panel" role="tabpanel" aria-labelledby="search-heading">
          <p class="sc-eyebrow">Natural-language search</p><h2 id="search-heading">What sounds good?</h2>
          <p>Try “vegetarian dinner under Rs. 150” or “homemade paneer dishes”. Search results come from current in-stock listings in the selected society.</p>
          <form class="search-form" (ngSubmit)="searchMeals()"><label class="sc-field" for="meal-query">Describe the food you want<input id="meal-query" name="query" [(ngModel)]="searchQuery" maxlength="500" required placeholder="Vegetarian dinner under Rs. 150"></label><button class="sc-button sc-button--primary" type="submit" [disabled]="busy() || !societyId()">{{ busy() && activeRequest() === 'search' ? 'Searching…' : 'Search meals' }}</button></form>
          @if (searchError()) { <p class="sc-state sc-state--error" role="alert">{{ searchError() }}</p> }
          @if (searchResult(); as result) {
            <p class="sc-note" role="status">{{ result.note }} <span class="sc-source">{{ result.source === 'AI' ? 'AI filters' : 'Standard search' }}</span></p>
            @if (!result.listings.length) { <p class="sc-empty">No available listings matched. Try another ingredient or adjust the query.</p> }
            <div class="sc-grid cards">@for (meal of result.listings; track meal.id) { <article class="meal-card"><p class="sc-eyebrow">{{ meal.foodCategories || 'Home-cooked' }}</p><h3>{{ meal.title }}</h3><p>{{ meal.description }}</p><small>By {{ meal.chefName }} · {{ meal.availableQuantity }} available</small><strong>{{ meal.pricePaise / 100 | currency:'INR' }}</strong><a [routerLink]="['/marketplace']" [queryParams]="{societyId: societyId(), q: searchQuery}">Open listing menu</a></article>}</div>
          }
        </section>
      }

      @if (tab() === 'chat') {
        <section class="sc-panel chat-panel" role="tabpanel" aria-labelledby="chat-heading">
          <p class="sc-eyebrow">Resident support</p><h2 id="chat-heading">Ask a neighbourly question</h2>
          <p>Ask about meals, navigation, order status, pickup, payment or complaints. The assistant cannot change orders or initiate payments or refunds.</p>
          <div class="chat-log" aria-live="polite" aria-relevant="additions text">@for(turn of chatTurns(); track $index) { <article [class.chat-user]="turn.role === 'resident'"><strong>{{ turn.role === 'resident' ? 'You' : 'Assistant' }}</strong><p>{{ turn.text }}</p>@if(turn.source){<small>{{turn.source === 'AI' ? 'AI response' : 'Help guide'}}</small>}</article> }@if (!chatTurns().length) { <p class="sc-empty">Try: “How do I check my pickup details?”</p> }</div>
          <form class="search-form" (ngSubmit)="ask()"><label class="sc-field" for="assistant-question">Your question<textarea id="assistant-question" name="question" [(ngModel)]="question" maxlength="1200" required placeholder="Ask about your latest order…"></textarea></label><button class="sc-button sc-button--primary" [disabled]="chatBusy() || !question.trim()">{{ chatBusy() ? 'Thinking…' : 'Send question' }}</button></form>
          @if (chatError()) { <p class="sc-state sc-state--error" role="alert">{{ chatError() }}</p> }
        </section>
      }

      @if (tab() === 'chef' && isChef()) {
        <section class="sc-panel" role="tabpanel" aria-labelledby="chef-heading">
          <p class="sc-eyebrow">Chef workspace</p><h2 id="chef-heading">Chef studio</h2>
          <div class="chef-studio">
            <section class="sc-subpanel"><h3>Draft a menu description</h3><p>Use only the details you supply. Review and edit before the existing listing form saves anything.</p>
              <label class="sc-field" for="dish-name">Dish name<input id="dish-name" [(ngModel)]="dishName" maxlength="120" required></label>
              <label class="sc-field" for="dish-ingredients">Ingredients<textarea id="dish-ingredients" [(ngModel)]="ingredients" maxlength="500" required></textarea></label>
              <label class="sc-field" for="diet-category">Dietary category<input id="diet-category" [(ngModel)]="dietaryCategory" maxlength="80" placeholder="Vegetarian"></label>
              <label class="sc-field" for="portion-info">Portion information<input id="portion-info" [(ngModel)]="portionInformation" maxlength="120" placeholder="One serving"></label>
              <label class="sc-field" for="prep-details">Preparation details<textarea id="prep-details" [(ngModel)]="preparationDetails" maxlength="300"></textarea></label>
              <label class="sc-field" for="special-details">Special characteristics<input id="special-details" [(ngModel)]="specialCharacteristics" maxlength="300"></label>
              <button class="sc-button sc-button--primary" (click)="generateDescription()" [disabled]="busy() || !dishName.trim() || !ingredients.trim() || !preparationDetails.trim()">{{ busy() && activeRequest() === 'description' ? 'Drafting…' : descriptionDraft() ? 'Regenerate draft' : 'Generate draft' }}</button>
              @if (descriptionError()) { <p class="sc-state sc-state--error" role="alert">{{ descriptionError() }}</p> }
              @if (descriptionDraft(); as draft) { <label class="sc-field" for="draft-output">Editable suggestion<textarea id="draft-output" [(ngModel)]="editableDescription" maxlength="2000"></textarea></label><p class="sc-note">{{ draft.reviewNotice }} · {{ draft.source === 'AI' ? 'AI draft' : 'Fact-only template' }}</p><button class="sc-button" (click)="useDescription()" [disabled]="!editableDescription.trim()">Review in listing form</button> }
            </section>
            <section class="sc-subpanel"><h3>Menu and demand suggestions</h3><label class="sc-field" for="chef-topic">What would you like suggestions about?<input id="chef-topic" [(ngModel)]="chefTopic" maxlength="200" placeholder="Inventory planning and menu mix"></label><button class="sc-button sc-button--primary" (click)="loadChefAdvice()" [disabled]="busy()">{{ busy() && activeRequest() === 'advice' ? 'Reviewing data…' : 'Get suggestions' }}</button>
              @if (adviceError()) { <p class="sc-state sc-state--error" role="alert">{{ adviceError() }}</p> }
              @if (chefAdvice(); as advice) { <p class="sc-note">{{ advice.note }} · {{ advice.source === 'AI' ? 'AI suggestions' : 'Rule-based guidance' }}</p><h4>Observed Marketplace metrics</h4><ul class="metrics">@for(metric of advice.observedMetrics;track metric.label){<li><strong>{{metric.value}}</strong> {{metric.unit}} · {{metric.label}} · {{metric.period}}</li>}</ul><h4>Suggestions to consider</h4><ul>@for(suggestion of advice.suggestions;track suggestion){<li>{{suggestion}}</li>}</ul> }
            </section>
          </div>
        </section>
      }
      <footer class="ai-privacy">AI suggestions are advisory and may fall back to local rules when the provider is unavailable. SocietyCrave continues to calculate prices, enforce membership and control order state.</footer>
    </main>
  `,
})
export class AiWorkspacePage {
  private readonly api = inject(ApiService);
  private readonly auth = inject(AuthService);
  private readonly societyContext = inject(SocietyContextService);
  private readonly drafts = inject(AiDraftService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly isChef = signal(false);
  readonly isResident = computed(() => this.auth.currentUser()?.role === 'RESIDENT' || !this.auth.currentUser()?.role);
  readonly memberships = signal<Membership[]>([]);
  readonly membershipsLoading = signal(true);
  readonly societyId = signal('');
  readonly tab = signal<WorkspaceTab>('discover');
  readonly pageError = signal('');
  readonly busy = signal(false);
  readonly activeRequest = signal('');
  readonly recommendations = signal<AiRecommendationResponse | null>(null);
  readonly recommendationError = signal('');
  readonly searchResult = signal<AiSearchResponse | null>(null);
  readonly searchError = signal('');
  readonly descriptionDraft = signal<AiDescriptionDraft | null>(null);
  readonly descriptionError = signal('');
  readonly chefAdvice = signal<AiChefAdvice | null>(null);
  readonly adviceError = signal('');
  readonly chatTurns = signal<{ role: 'resident'|'assistant'; text: string; source?: string }[]>([]);
  readonly chatError = signal('');
  readonly chatBusy = signal(false);
  dietary = '';
  minimumRupees: number | null = null;
  maximumRupees: number | null = null;
  searchQuery = '';
  question = '';
  dishName = '';
  ingredients = '';
  dietaryCategory = 'Vegetarian';
  portionInformation = '';
  preparationDetails = '';
  specialCharacteristics = '';
  editableDescription = '';
  chefTopic = '';
  private requestEpoch = 0;
  private readonly societyContextReady = signal(false);

  constructor() {
    effect(() => {
      const activeSociety = this.societyContext.activeSocietyId(); this.societyContext.revision();
      if (!this.societyContextReady() || !activeSociety || activeSociety === this.societyId()) return;
      if (this.memberships().some(item => item.status === 'ACTIVE' && item.societyId === activeSociety)) this.selectSociety(activeSociety);
    });
    const initialVersion = this.auth.sessionVersion();
    effect(() => {
      const version = this.auth.sessionVersion();
      if (version !== initialVersion) {
        this.chatTurns.set([]);
        this.recommendations.set(null);
        this.searchResult.set(null);
      }
    });
    if (this.isResident()) {
      this.api.activeMemberships().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: rows => {
          const active = rows.filter(row => row.status === 'ACTIVE');
          this.memberships.set(active);
          const userId = this.auth.currentUser()?.id;
          const selected = userId ? this.societyContext.initialize(userId, active) : (active.length === 1 ? active[0].societyId : '');
          this.societyId.set(selected);
          this.societyContextReady.set(true);
          this.membershipsLoading.set(false);
        },
        error: () => { this.pageError.set('Society memberships could not be loaded.'); this.membershipsLoading.set(false); },
      });
    } else this.membershipsLoading.set(false);
    // A resident can also be a chef; the server-owned profile is the source of that permission.
    this.api.chef().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => this.isChef.set(true),
      error: () => this.isChef.set(false),
    });
  }

  selectSociety(id: string): void {
    const userId = this.auth.currentUser()?.id;
    if (!this.memberships().some(row => row.status === 'ACTIVE' && row.societyId === id)) return;
    if (userId && !this.societyContext.select(userId, id, this.memberships())) return;
    this.requestEpoch++;
    this.busy.set(false); this.activeRequest.set('');
    this.societyId.set(id);
    this.recommendations.set(null);
    this.searchResult.set(null);
    this.recommendationError.set('');
    this.searchError.set('');
  }

  loadRecommendations(): void {
    if (!this.societyId() || this.busy()) return;
    if (this.minimumRupees != null && this.maximumRupees != null && this.minimumRupees > this.maximumRupees) {
      this.recommendationError.set('Minimum price must be no greater than maximum price.'); return;
    }
    const epoch = this.auth.sessionVersion();
    const requestId = ++this.requestEpoch;
    this.busy.set(true); this.activeRequest.set('recommend'); this.recommendationError.set('');
    this.api.aiRecommendations({
      societyId: this.societyId(), dietaryPreferences: this.dietary.split(',').map(value => value.trim()).filter(Boolean).slice(0, 8),
      minPricePaise: this.minimumRupees == null ? null : Math.round(this.minimumRupees * 100),
      maxPricePaise: this.maximumRupees == null ? null : Math.round(this.maximumRupees * 100),
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: result => { if (epoch === this.auth.sessionVersion() && requestId === this.requestEpoch) this.recommendations.set(result); this.finish(requestId); },
      error: () => { if (epoch === this.auth.sessionVersion()) this.recommendationError.set('Recommendations could not be loaded. Your marketplace menu is still available.'); this.finish(requestId); },
    });
  }

  searchMeals(): void {
    if (!this.societyId() || !this.searchQuery.trim() || this.busy()) return;
    const epoch = this.auth.sessionVersion(); const requestId = ++this.requestEpoch;
    this.busy.set(true); this.activeRequest.set('search'); this.searchError.set('');
    this.api.aiNaturalSearch({ societyId: this.societyId(), query: this.searchQuery.trim() }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: result => { if (epoch === this.auth.sessionVersion() && requestId === this.requestEpoch) this.searchResult.set(result); this.finish(requestId); },
      error: () => { if (epoch === this.auth.sessionVersion()) this.searchError.set('Meal search is unavailable. Open Marketplace for standard filters.'); this.finish(requestId); },
    });
  }

  generateDescription(): void {
    if (this.busy()) return;
    const requestId = ++this.requestEpoch; this.busy.set(true); this.activeRequest.set('description'); this.descriptionError.set('');
    this.api.aiListingDescription({ dishName:this.dishName.trim(), ingredients:this.ingredients.trim(), dietaryCategory:this.dietaryCategory.trim(),
      portionInformation:this.portionInformation.trim(), preparationDetails:this.preparationDetails.trim(), specialCharacteristics:this.specialCharacteristics.trim() })
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: draft => { if (requestId === this.requestEpoch) { this.descriptionDraft.set(draft); this.editableDescription = draft.description; } this.finish(requestId); },
        error: () => { this.descriptionError.set('A draft could not be generated. Check the fields or write the description yourself.'); this.finish(requestId); },
      });
  }

  useDescription(): void {
    this.drafts.setDescription(this.editableDescription.trim());
    this.router.navigateByUrl('/chef/listings');
  }

  loadChefAdvice(): void {
    if (this.busy()) return;
    const requestId = ++this.requestEpoch; this.busy.set(true); this.activeRequest.set('advice'); this.adviceError.set('');
    this.api.aiChefAdvice(this.chefTopic.trim()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: result => { if (requestId === this.requestEpoch) this.chefAdvice.set(result); this.finish(requestId); },
      error: () => { this.adviceError.set('Chef statistics are unavailable. No listing or inventory was changed.'); this.finish(requestId); },
    });
  }

  ask(): void {
    if (!this.question.trim() || this.chatBusy()) return;
    const text = this.question.trim(); const epoch = this.auth.sessionVersion();
    this.chatTurns.update(turns => [...turns, { role:'resident' as const, text }].slice(-16));
    this.question = ''; this.chatBusy.set(true); this.chatError.set('');
    this.api.aiChat(text).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (reply: AiChatResponse) => {
        if (epoch === this.auth.sessionVersion()) this.chatTurns.update(turns => [...turns, { role:'assistant' as const, text:reply.answer, source:reply.source }].slice(-16));
        this.chatBusy.set(false);
      },
      error: () => { if (epoch === this.auth.sessionVersion()) this.chatError.set('The assistant could not answer. Use the order, payment or complaint pages directly.'); this.chatBusy.set(false); },
    });
  }

  private finish(requestId: number): void {
    if (requestId === this.requestEpoch) { this.busy.set(false); this.activeRequest.set(''); }
  }
}
