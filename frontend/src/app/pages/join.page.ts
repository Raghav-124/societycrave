import { CommonModule } from '@angular/common';
import { DestroyRef, AfterViewInit, Component, ElementRef, OnDestroy, ViewChild, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import * as L from 'leaflet';
import { ApiService, DiscoveryProviderStatus, Society, SocietyDiscoveryResponse } from '../services/api.service';
import { AuthService } from '../services/auth.service';
import { AccountMenuComponent } from '../components/account-menu.component';
import { BrandComponent } from '../components/brand.component';

interface Point { latitude: number; longitude: number; accuracyMeters: number; }
type LastDiscovery = { kind: 'search'; query: string } | { kind: 'nearby'; latitude: number; longitude: number; radiusKm:number };

@Component({
  standalone: true,
  imports: [CommonModule, FormsModule, AccountMenuComponent, BrandComponent],
  styleUrl: './join.page.scss',
  template: `
    <main class="join-shell">
      <header class="join-header">
        <app-brand />
        <app-account-menu />
      </header>

      <section class="intro">
        <p class="eyebrow">Step 1 of 2 · Find your society</p>
        <h1 class="serif">A good meal starts<br><em>close to home.</em></h1>
        <p class="lead">Choose the society where you live to see food made by neighbours nearby.</p>
      </section>

      <section class="discovery-shell" aria-label="Find and confirm your society">
        <form class="search-form" (ngSubmit)="search()">
          <label class="search-field" for="society-search">
            <span aria-hidden="true">⌕</span>
            <input id="society-search" name="query" [(ngModel)]="query" type="search"
              placeholder="Society, apartment, locality, city or PIN" autocomplete="off"
              aria-describedby="search-help" />
          </label>
          <button class="btn btn-primary" type="submit" [disabled]="loading() || !query.trim()">
            {{ loading() && lastDiscovery()?.kind === 'search' ? 'Searching…' : 'Search' }}
          </button>
          <button class="location-button" type="button" (click)="findNearby()" [disabled]="loading()">
            <span aria-hidden="true">⌖</span> Use my current location
          </button>
        </form>
        <p id="search-help" class="privacy-note">Search runs only when you submit. Location is optional and used to find nearby residential places.</p>

        @if (error()) { <p class="alert error" role="alert">{{ error() }}</p> }
        @if (membershipError()) { <p class="alert error" role="alert">{{ membershipError() }}</p> }
        @if (providerMessage()) {
          <div class="alert provider-message" role="status">
            <span>{{ providerMessage() }}</span>
            @if (canRetry()) { <button class="text-button" type="button" (click)="retryDiscovery()">Try again</button> }
          </div>
        }

        <div class="location-summary" *ngIf="locationLabel()">
          <span class="location-pin" aria-hidden="true">●</span>
          <span><strong>{{ locationLabel() }}</strong><small *ngIf="locationAccuracy()">Approximate location · accuracy ±{{ locationAccuracy() | number:'1.0-0' }} m</small></span>
        </div>

        <div class="discovery-layout">
          <section class="map-panel" aria-label="Society map">
            <div class="map-heading"><div><p class="eyebrow">Explore the map</p><h2>Places near you</h2></div>
              <label class="radius-control">Search radius
                <select aria-label="Discovery radius" name="radiusKm" [ngModelOptions]="{standalone:true}" [ngModel]="radiusKm()" (ngModelChange)="setRadius($event)">
                  @for (radius of radiusOptions; track radius) { <option [ngValue]="radius">{{ radius }} km</option> }
                </select>
              </label>
            </div>
            <div class="map-frame">
              <div #mapElement class="map" role="application" tabindex="0" aria-label="Interactive map. Use arrow keys to pan and plus or minus to zoom."></div>
              <button class="map-recenter" type="button" (click)="recenterMap()" [disabled]="!currentLocation()" aria-label="Recenter map on your current location">◎</button>
              @if (mapMoved()) { <button class="map-search-area" type="button" (click)="searchMapArea()" [disabled]="loading()">Search this area</button> }
              @if (loading()) { <div class="map-loading" role="status">Finding residential places…</div> }
            </div>
            <div class="map-footer">
              <span>Pan and zoom to explore. Search this area runs only when selected.</span>
              <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener noreferrer">Map and place data © OpenStreetMap contributors</a>
            </div>
          </section>

          <section class="results-panel" aria-labelledby="results-heading" aria-live="polite">
              <div class="results-heading"><div><p class="eyebrow">{{ lastDiscovery()?.kind === 'nearby' ? 'Sorted by distance' : 'Search results' }}</p><h2 id="results-heading">Choose your society</h2></div><span class="result-count">{{ results().length }}</span></div>
            <button class="text-button add-society-link" type="button" (click)="openManualSociety()">Can't find your society? Add your society</button>

            @if (loading()) { <p class="state-card" role="status">Looking for residential societies…</p> }
            @else if (!results().length && searched()) {
              <div class="state-card empty-state"><strong>No society results yet</strong><p>Try a nearby locality, city or PIN, or move the map and search that area.</p>
                @if (lastDiscovery()?.kind === 'nearby' && radiusKm() < 50) { <button class="text-button" type="button" (click)="expandRadius()">Expand search radius</button> }
              </div>
            }
            @else if (!results().length) {
              <div class="state-card empty-state"><strong>Your neighbourhood is ready to explore</strong><p>Search by name or use your current location to see real residential places.</p></div>
            }
            @else {
              <div class="society-list" aria-label="Society search results">
                @for (society of results(); track societyKey(society)) {
                  <article class="society-card" [class.candidate]="societyKey(candidate()) === societyKey(society)" [class.confirmed]="societyKey(selected()) === societyKey(society)">
                    <button class="society-choice" type="button" (click)="chooseSociety(society)" [attr.aria-pressed]="societyKey(candidate()) === societyKey(society) || societyKey(selected()) === societyKey(society)">
                      <span class="society-icon" aria-hidden="true">⌂</span>
                      <span class="society-copy"><strong>{{ society.name }}</strong><span>{{ displayArea(society) }}</span>
                        @if (hasValidDistance(society.distanceKm)) { <small>{{ society.distanceKm | number:'1.1-1' }} km away</small> }
                        @if (society.persisted || society.registered) { <small class="saved-label">Already in SocietyCrave</small> }
                      </span>
                      <span class="choice-arrow" aria-hidden="true">›</span>
                    </button>
                  </article>
                }
              </div>
            }

            @if (candidate() && !selected()) {
              <div class="confirmation-card" aria-labelledby="confirm-heading">
                <p class="eyebrow">Confirm your place</p>
                <h3 id="confirm-heading">{{ candidate()?.name }}</h3>
                <p>{{ displayArea(candidate()) }}</p>
                <p class="privacy-note">We will add this residential place to SocietyCrave if it is not already saved. Your flat number and self-declaration come next.</p>
                @if (candidate()?.residentialClassification === 'AMBIGUOUS_APARTMENT') {
                  <label class="declaration apartment-confirmation"><input type="checkbox" [(ngModel)]="confirmResidentialUse" name="confirmResidentialUse" /> <span>I confirm this apartment is used as a residential society.</span></label>
                }
                <div class="confirmation-actions">
                  <button class="btn btn-primary" type="button" (click)="confirmSociety()" [disabled]="registering() || joining() || (candidate()?.residentialClassification === 'AMBIGUOUS_APARTMENT' && !confirmResidentialUse)">
                    {{ registering() ? 'Confirming…' : 'Confirm this society' }}
                  </button>
                  <button class="text-button" type="button" (click)="cancelSelection()" [disabled]="registering()">Choose another</button>
                </div>
              </div>
            }

            @if (manualMode()) {
              <form class="manual-society-form" (ngSubmit)="submitManualSociety()" #manualForm="ngForm">
                <p class="eyebrow">Add a residential society</p><h3>Can't find your society?</h3>
                <p class="privacy-note">Place a pin on the map, review the address and declare that this is a residential society. Resident submissions are labelled as unverified for admin review.</p>
                <label>Society name<input name="manualName" required maxlength="255" [(ngModel)]="manualName" /></label>
                <label>Address<input name="manualAddress" required maxlength="2048" [(ngModel)]="manualAddress" /></label>
                <div class="manual-grid"><label>Locality<input name="manualLocality" required maxlength="255" [(ngModel)]="manualLocality" /></label><label>City<input name="manualCity" required maxlength="255" [(ngModel)]="manualCity" /></label></div>
                <div class="manual-grid"><label>State<input name="manualState" required maxlength="128" [(ngModel)]="manualState" /></label><label>PIN code<input name="manualPinCode" required pattern="[1-9][0-9]{5}" maxlength="6" [(ngModel)]="manualPinCode" /></label></div>
                <p class="pin-readout" role="status">{{ manualPin() ? 'Map pin: ' + manualPin()!.latitude.toFixed(5) + ', ' + manualPin()!.longitude.toFixed(5) : 'Click the map to place the society pin.' }}</p>
                @if (manualCandidates().length) { <div class="candidate-suggestions" role="status"><strong>Nearby matches to review</strong>@for (match of manualCandidates();track societyKey(match)){<button type="button" class="text-button" (click)="chooseSociety(match)">{{match.name}} · {{displayArea(match)}}</button>}<label class="declaration"><input type="checkbox" name="confirmDistinct" [(ngModel)]="confirmDistinct"/><span>I checked these suggestions; my submission is a different society.</span></label></div> }
                <label class="declaration"><input type="checkbox" name="manualResidential" required [(ngModel)]="manualDeclaration"/><span>I declare that these details describe a residential society. This submission is not independently verified.</span></label>
                @if (manualError()) { <p class="alert error" role="alert">{{manualError()}}</p> }
                <button class="btn btn-primary" type="submit" [disabled]="manualForm.invalid || !manualPin() || manualSubmitting() || (manualCandidates().length > 0 && !confirmDistinct)">{{manualSubmitting()?'Submitting…':'Review and add society'}}</button>
                <button class="text-button" type="button" (click)="closeManualSociety()">Cancel</button>
              </form>
            }

            @if (selected()) {
              <form class="membership-card" (ngSubmit)="join()" #membershipForm="ngForm">
                <p class="eyebrow">Step 2 of 2 · Set up membership</p>
                <h3>Welcome to {{ selected()?.name }}</h3>
                <p>{{ displayArea(selected()) }}</p>
                <label for="unit-number">Flat or house number
                  <input id="unit-number" name="unitNumber" required maxlength="32" pattern="[A-Za-z0-9](?:[A-Za-z0-9 ]|/|-){0,31}" [(ngModel)]="unitNumber" placeholder="For example, A-402" />
                </label>
                <label class="declaration" for="self-declared">
                  <input id="self-declared" name="selfDeclared" type="checkbox" required [(ngModel)]="selfDeclared" />
                  <span>I declare that I live in this society. This is self-declared and does not independently verify residence.</span>
                </label>
                <button class="btn btn-primary" type="submit" [disabled]="joining() || membershipForm.invalid">
                  {{ joining() ? 'Activating membership…' : 'Activate membership' }}
                </button>
              </form>
            }
          </section>
        </div>
      </section>
    </main>
  `,
})
/** Coordinates explicit map/search selection with server-verified society registration and membership setup. */
export class JoinPage implements AfterViewInit, OnDestroy {
  @ViewChild('mapElement') private mapElement?: ElementRef<HTMLDivElement>;

  private readonly destroyRef = inject(DestroyRef);
  private readonly api = inject(ApiService);
  readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private map?: L.Map;
  private resultMarkers = L.layerGroup();
  private locationMarkers = L.layerGroup();
  private searchRadiusLayer = L.layerGroup();
  private manualPinLayer = L.layerGroup();
  private resizeObserver?: ResizeObserver;
  private requestSequence = 0;
  private programmaticMapMove = false;
  private readonly locationAccuracyLimitMeters = 5_000;

  query = '';
  unitNumber = '';
  selfDeclared = false;
  confirmResidentialUse=false;
  readonly radiusOptions=[5,10,25,50];
  readonly radiusKm=signal(10);
  readonly manualMode=signal(false);
  readonly manualPin=signal<Point|null>(null);
  readonly manualCandidates=signal<Society[]>([]);
  readonly manualSubmitting=signal(false);
  readonly manualError=signal('');
  manualName='';manualAddress='';manualLocality='';manualCity='';manualState='';manualPinCode='';manualDeclaration=false;confirmDistinct=false;
  readonly results = signal<Society[]>([]);
  readonly error = signal('');
  readonly membershipError = signal('');
  readonly providerMessage = signal('');
  readonly providerStatus = signal<DiscoveryProviderStatus>('EMPTY');
  readonly locationLabel = signal('');
  readonly locationAccuracy = signal<number | null>(null);
  readonly loading = signal(false);
  readonly searched = signal(false);
  readonly mapMoved = signal(false);
  readonly currentLocation = signal<Point | null>(null);
  readonly candidate = signal<Society | null>(null);
  readonly selected = signal<Society | null>(null);
  readonly registering = signal(false);
  readonly joining = signal(false);
  readonly lastDiscovery = signal<LastDiscovery | null>(null);

  canRetry(): boolean {
    return ['TIMEOUT', 'HTTP_REJECTED', 'INVALID_RESPONSE', 'CONNECTIVITY_FAILURE', 'THROTTLED']
      .includes(this.providerStatus());
  }

  ngAfterViewInit(): void {
    if (!this.mapElement) return;
    this.map = L.map(this.mapElement.nativeElement, { scrollWheelZoom: false, keyboard: true, zoomControl: true })
      .setView([23.2599, 77.4126], 12);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap contributors</a>',
    }).addTo(this.map);
    this.resultMarkers.addTo(this.map);
    this.locationMarkers.addTo(this.map);
    this.searchRadiusLayer.addTo(this.map);
    this.manualPinLayer.addTo(this.map);
    this.map.on('click', event => {
      if (!this.manualMode()) return;
      const point: Point = { latitude:event.latlng.lat, longitude:event.latlng.lng, accuracyMeters:0 };
      this.manualPin.set(point);
      this.manualPinLayer.clearLayers();
      L.marker([point.latitude,point.longitude],{title:'Society submission pin',keyboard:true}).addTo(this.manualPinLayer);
    });
    this.map.on('moveend', () => {
      if (!this.programmaticMapMove && this.searched()) {
        this.mapMoved.set(true);
        const center=this.map?.getCenter();if(center)this.drawSearchRadius(center.lat,center.lng);
      }
    });
    if (typeof ResizeObserver !== 'undefined') {
      this.resizeObserver = new ResizeObserver(() => this.map?.invalidateSize());
      this.resizeObserver.observe(this.mapElement.nativeElement);
    }
    window.setTimeout(() => this.map?.invalidateSize(), 0);
  }

  ngOnDestroy(): void {
    this.resizeObserver?.disconnect();
    this.map?.remove();
  }

  search(): void {
    const query = this.query.trim();
    if (!query || this.loading() || this.registering() || this.joining()) return;
    this.error.set('');
    this.membershipError.set('');
    this.providerMessage.set('');
    this.candidate.set(null);
    this.selected.set(null);
    this.searched.set(true);
    this.lastDiscovery.set({ kind: 'search', query });
    const sequence = ++this.requestSequence;
    this.loading.set(true);
    this.api.searchSocietyDiscovery(query).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: response => this.applyResponse(response, sequence, true),
      error: () => this.failRequest(sequence, 'Society search is temporarily unavailable. Check your connection and try again.'),
    });
  }

  findNearby(): void {
    if (this.loading() || this.registering() || this.joining()) return;
    if (!navigator.geolocation) {
      this.error.set('This browser cannot share a location. Search by society, locality, city or PIN instead.');
      return;
    }
    this.error.set('');
    this.membershipError.set('');
    this.providerMessage.set('');
    this.loading.set(true);
    navigator.geolocation.getCurrentPosition(position => {
      if (this.destroyRef.destroyed) return;
      const point: Point = {
        latitude: position.coords.latitude,
        longitude: position.coords.longitude,
        accuracyMeters: position.coords.accuracy,
      };
      if (!this.validCoordinates(point.latitude, point.longitude)) {
        this.loading.set(false);
        this.error.set('The browser returned an invalid location. Search manually instead.');
        return;
      }
      this.currentLocation.set(point);
      this.locationAccuracy.set(Number.isFinite(point.accuracyMeters) ? point.accuracyMeters : null);
      this.showCurrentLocation(point);
      this.moveMap(point.latitude, point.longitude, 14);
      if (!Number.isFinite(point.accuracyMeters) || point.accuracyMeters > this.locationAccuracyLimitMeters) {
        this.loading.set(false);
        this.error.set(`Your location is too approximate for a useful ${this.radiusKm()} km search. Move to a clearer area or search manually.`);
        return;
      }
      this.loading.set(false);
      this.drawSearchRadius(point.latitude,point.longitude);
      this.loadNearbyAt(point.latitude, point.longitude);
    }, positionError => {
      if (this.destroyRef.destroyed) return;
      this.loading.set(false);
      const message = positionError.code === 1
        ? 'Location permission was denied. Search by society, locality, city or PIN instead.'
        : positionError.code === 3
          ? 'Finding your location timed out. Try again or search manually.'
          : 'Your location is unavailable. Search by society, locality, city or PIN instead.';
      this.error.set(message);
    }, { enableHighAccuracy: false, timeout: 10_000, maximumAge: 300_000 });
  }

  searchMapArea(): void {
    if (!this.map || this.loading() || this.registering() || this.joining()) return;
    const center = this.map.getCenter();
    this.loadNearbyAt(center.lat, center.lng);
  }

  setRadius(value:number):void{
    const radius=Number(value);if(!this.radiusOptions.includes(radius))return;
    this.radiusKm.set(radius);
    const last=this.lastDiscovery();
    const center=last?.kind==='nearby'?{lat:last.latitude,lng:last.longitude}:this.map?.getCenter();
    if(center)this.drawSearchRadius(center.lat,center.lng);
  }

  expandRadius():void{
    const next=this.radiusOptions.find(value=>value>this.radiusKm());if(next===undefined)return;
    this.setRadius(next);
    const center=this.lastDiscovery();if(center?.kind==='nearby')this.loadNearbyAt(center.latitude,center.longitude);
  }

  recenterMap(): void {
    const point = this.currentLocation();
    if (point) this.moveMap(point.latitude, point.longitude, 14);
  }

  retryDiscovery(): void {
    const last = this.lastDiscovery();
    if (!last || this.loading() || this.registering() || this.joining()) return;
    if (last.kind === 'search') {
      this.query = last.query;
      this.search();
      return;
    }
    this.loadNearbyAt(last.latitude, last.longitude);
  }

  chooseSociety(society: Society): void {
    if (this.registering() || this.joining()) return;
    this.membershipError.set('');
    this.candidate.set(society);
    this.confirmResidentialUse=false;
    if (this.hasCoordinates(society)) this.moveMap(society.latitude!, society.longitude!, 16);
  }

  confirmSociety(): void {
    const society = this.candidate();
    if (!society || this.registering() || this.joining()) return;
    this.membershipError.set('');
    if (this.isPersisted(society)) {
      this.selected.set(society);
      this.candidate.set(null);
      return;
    }
    if(society.residentialClassification==='AMBIGUOUS_APARTMENT'&&!this.confirmResidentialUse){
      this.membershipError.set('Confirm that this apartment is used as a residential society before continuing.');
      return;
    }
    if (society.source !== 'OPENSTREETMAP' || !this.externalIdentity(society)) {
      this.membershipError.set('This result has no verifiable OpenStreetMap place identity. Choose another result.');
      return;
    }

    const selectedKey = this.societyKey(society);
    this.registering.set(true);
    this.api.registerExternalSociety({ source: society.source!, externalPlaceId: society.externalPlaceId!, residentialUseConfirmed:this.confirmResidentialUse })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: registered => {
          this.registering.set(false);
          if (!this.isPersisted(registered) || registered.source !== society.source
            || registered.externalPlaceId !== society.externalPlaceId) {
            this.membershipError.set('Identity returned a different place than the one selected. Search again before continuing.');
            return;
          }
          this.results.update(results => results.map(item => this.societyKey(item) === selectedKey ? registered : item));
          this.candidate.set(null);
          this.selected.set(registered);
        },
        error: () => {
          this.registering.set(false);
          this.membershipError.set('Identity could not verify this residential place. Retry or select another result.');
        },
      });
  }

  cancelSelection(): void {
    if (this.registering()) return;
    this.candidate.set(null);
    this.membershipError.set('');
  }

  join(): void {
    const society = this.selected();
    const unit = this.unitNumber.trim();
    if (this.joining()) return;
    if (!society || !this.isPersisted(society)
      || !/^[A-Za-z0-9][A-Za-z0-9 /-]{0,31}$/.test(unit) || !this.selfDeclared) {
      this.membershipError.set('Enter a valid flat or house number and accept the residence declaration.');
      return;
    }
    this.joining.set(true);
    this.membershipError.set('');
    this.api.joinSociety({ societyId: society.id!, unitNumber: unit, selfDeclared: true })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => this.completeOnboarding(),
        error: response => {
          if (response.status !== 409) {
            this.joining.set(false);
            this.membershipError.set('We could not activate membership. Check the details and try again.');
            return;
          }
          this.api.activeMemberships().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
            next: memberships => {
              const existing = memberships.some(item => item.societyId === society.id);
              this.joining.set(false);
              if (existing) this.completeOnboarding();
              else this.membershipError.set('A membership already exists for this society. Contact support if it is not visible.');
            },
            error: () => {
              this.joining.set(false);
              this.membershipError.set('A membership may already exist, but its status could not be checked. Retry shortly.');
            },
          });
        },
      });
  }

  societyKey(society: Society | null | undefined): string {
    if (!society) return '';
    if (typeof society.id === 'string' && society.id.trim()) return `db:${society.id}`;
    if (society.source && this.externalIdentity(society)) return `external:${society.source}:${society.externalPlaceId}`;
    return `unverified:${society.name}:${society.latitude ?? ''}:${society.longitude ?? ''}`;
  }

  hasValidDistance(distance: number | null | undefined): boolean {
    return typeof distance === 'number' && Number.isFinite(distance) && distance >= 0;
  }

  displayArea(society: Society | null | undefined): string {
    if (!society) return '';
    const locality = society.locality?.trim();
    const city = society.city?.trim();
    return [locality, city].filter(Boolean).filter((value, index, values) => index === 0 || value !== values[0]).join(', ')
      || society.address?.trim() || 'Residential place';
  }

  openManualSociety():void{
    this.manualMode.set(true);this.manualError.set('');this.manualCandidates.set([]);this.confirmDistinct=false;this.manualDeclaration=false;
    const center=this.map?.getCenter();const point=this.currentLocation()??(center?{latitude:center.lat,longitude:center.lng,accuracyMeters:0}:null);
    if(point){this.manualPin.set(point);this.manualPinLayer.clearLayers();L.marker([point.latitude,point.longitude],{title:'Society submission pin',keyboard:true}).addTo(this.manualPinLayer);}
  }

  closeManualSociety():void{
    if(this.manualSubmitting())return;
    this.manualMode.set(false);this.manualError.set('');this.manualCandidates.set([]);this.manualPinLayer.clearLayers();
  }

  submitManualSociety():void{
    const pin=this.manualPin();if(!pin||this.manualSubmitting())return;
    this.manualError.set('');this.manualSubmitting.set(true);
    const idempotencyKey=globalThis.crypto?.randomUUID?.().replaceAll('-','')??`${Date.now()}_${Math.random().toString(36).slice(2)}`;
    this.api.registerManualSociety({idempotencyKey,name:this.manualName,address:this.manualAddress,locality:this.manualLocality,
      city:this.manualCity,state:this.manualState,pinCode:this.manualPinCode,latitude:pin.latitude,longitude:pin.longitude,
      residentialDeclarationAccepted:this.manualDeclaration,confirmDistinctFromSuggestions:this.confirmDistinct})
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next:response=>{
          this.manualSubmitting.set(false);
          if(!response.society){this.manualCandidates.set(response.candidates??[]);this.manualError.set('Review possible nearby matches before submitting again.');return;}
          this.manualMode.set(false);this.manualCandidates.set([]);this.results.update(items=>[response.society!,...items]);
          this.candidate.set(null);this.selected.set(response.society);this.membershipError.set('');
        },
        error:error=>{
          this.manualSubmitting.set(false);
          const candidates=error?.error?.candidates as Society[]|undefined;
          if(error?.status===409&&Array.isArray(candidates)){this.manualCandidates.set(candidates);this.manualError.set('Review possible nearby matches. If yours is distinct, confirm below and submit again.');return;}
          this.manualError.set(error?.status===429?'Society submissions are temporarily limited. Try again later.':'Society details could not be saved. Check the fields and retry.');
        }
      });
  }

  private loadNearbyAt(latitude: number, longitude: number): void {
    if (this.loading()) return;
    this.error.set('');
    this.membershipError.set('');
    this.providerMessage.set('');
    this.searched.set(true);
    this.candidate.set(null);
    this.selected.set(null);
    this.lastDiscovery.set({ kind: 'nearby', latitude, longitude, radiusKm:this.radiusKm() });
    this.drawSearchRadius(latitude,longitude);
    this.mapMoved.set(false);
    const sequence = ++this.requestSequence;
    this.loading.set(true);
    this.api.nearbySocietyDiscovery(latitude, longitude, this.radiusKm()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: response => this.applyResponse(response, sequence, false),
      error: () => this.failRequest(sequence, 'Nearby society search could not reach Identity. Saved societies may still appear after retrying.'),
    });
  }

  private applyResponse(response: SocietyDiscoveryResponse, sequence: number, fitResults: boolean): void {
    if (sequence !== this.requestSequence || this.destroyRef.destroyed) return;
    const societies = response.societies ?? [];
    this.providerStatus.set(response.providerStatus);
    this.results.set(societies);
    this.loading.set(false);
    this.error.set('');
    this.providerMessage.set(this.providerMessageFor(response.providerStatus, societies.length));
    if (response.locality || response.city) this.locationLabel.set([response.locality, response.city].filter(Boolean).join(', '));
    if (!response.locality && !response.city && this.lastDiscovery()?.kind === 'nearby') {
      const last = this.lastDiscovery() as Extract<LastDiscovery, { kind: 'nearby' }>;
      this.locationLabel.set(`Near ${last.latitude.toFixed(3)}, ${last.longitude.toFixed(3)}`);
    }
    this.updateMap(societies, fitResults);
  }

  private failRequest(sequence: number, message: string): void {
    if (sequence !== this.requestSequence || this.destroyRef.destroyed) return;
    this.loading.set(false);
    this.error.set(message);
  }

  private providerMessageFor(status: DiscoveryProviderStatus, resultCount: number): string {
    if (status === 'SUCCESS') return '';
    if (status === 'PARTIAL') return 'The provider returned a limited result set. These results may be incomplete; search a more specific locality or expand the radius and search again.';
    if (status === 'EMPTY') return resultCount
      ? 'No additional residential places matched. Saved SocietyCrave societies are still shown.'
      : 'No residential places were found in this search. Try a broader locality or move the map.';
    if (status === 'DISABLED') return 'External place discovery is disabled. Saved societies remain available; search manually or contact support.';
    if (status === 'THROTTLED') return 'Place search is briefly rate-limited to respect OpenStreetMap services. Wait a moment, then retry.';
    if (status === 'TIMEOUT') return 'The place provider timed out. Saved societies remain available; retry or use manual search.';
    if (status === 'HTTP_REJECTED') return 'The place provider rejected this request. Saved societies remain available; retry later.';
    if (status === 'INVALID_RESPONSE') return 'The place provider returned data that could not be read. Saved societies remain available.';
    return 'The place provider could not be reached. Saved societies remain available; retry or search manually.';
  }

  private completeOnboarding(): void {
    this.auth.loadCurrentUser().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      // Membership activation is complete before the non-blocking profile-photo step begins.
      next: () => { this.joining.set(false); this.router.navigateByUrl('/profile?onboarding=photo'); },
      error: () => {
        this.joining.set(false);
        this.membershipError.set('Membership is active, but account state could not be refreshed. Reload to continue.');
      },
    });
  }

  private updateMap(societies: Society[], fitResults: boolean): void {
    this.resultMarkers.clearLayers();
    const located = societies.filter(society => this.hasCoordinates(society));
    located.forEach(society => {
      const key = this.societyKey(society);
      const marker = L.marker([society.latitude!, society.longitude!], {
        keyboard: true,
        title: `Choose ${society.name}`,
        alt: `Choose ${society.name}`,
        icon: L.divIcon({
          className: 'society-map-marker',
          html: '<span aria-hidden="true"></span>',
          iconSize: [30, 38],
          iconAnchor: [15, 34],
        }),
      });
      marker.bindTooltip(this.escapeHtml(society.name), { direction: 'top', offset: [0, -28] });
      marker.on('click', () => this.chooseSociety(society));
      marker.addTo(this.resultMarkers);
      if (key === this.societyKey(this.candidate()) || key === this.societyKey(this.selected())) {
        const element = marker.getElement();
        element?.classList.add('is-selected');
      }
    });
    if (fitResults && located.length === 1) this.moveMap(located[0].latitude!, located[0].longitude!, 15);
    if (fitResults && located.length > 1) {
      this.programmaticMapMove = true;
      this.map?.fitBounds(L.latLngBounds(located.map(society => [society.latitude!, society.longitude!])),
        { padding: [30, 30], maxZoom: 15, animate: false });
      window.setTimeout(() => { this.programmaticMapMove = false; }, 0);
    }
    window.setTimeout(() => this.map?.invalidateSize(), 0);
  }

  private showCurrentLocation(point: Point): void {
    this.locationMarkers.clearLayers();
    if (point.accuracyMeters > 0 && Number.isFinite(point.accuracyMeters)) {
      L.circle([point.latitude, point.longitude], {
        // Draw the reported accuracy instead of clipping it to the search radius; a large circle is a useful warning.
        radius: point.accuracyMeters,
        color: '#bd2f2f',
        weight: 1,
        fillColor: '#e97663',
        fillOpacity: 0.12,
        interactive: false,
      }).addTo(this.locationMarkers);
    }
    L.circleMarker([point.latitude, point.longitude], {
      radius: 7,
      color: '#ffffff',
      weight: 3,
      fillColor: '#2878d0',
      fillOpacity: 1,
    }).addTo(this.locationMarkers);
  }

  private drawSearchRadius(latitude:number,longitude:number):void{
    this.searchRadiusLayer.clearLayers();
    L.circle([latitude,longitude],{radius:this.radiusKm()*1000,color:'#a62325',weight:1,dashArray:'5 7',fillColor:'#bd2f2f',fillOpacity:.035,interactive:false}).addTo(this.searchRadiusLayer);
  }

  private moveMap(latitude: number, longitude: number, zoom: number): void {
    if (!this.map) return;
    this.programmaticMapMove = true;
    this.map.setView([latitude, longitude], zoom, { animate: false });
    window.setTimeout(() => { this.programmaticMapMove = false; }, 0);
  }

  private isPersisted(society: Society): boolean {
    return typeof society.id === 'string' && society.id.trim().length > 0;
  }

  private externalIdentity(society: Society): society is Society & { externalPlaceId: string } {
    return typeof society.externalPlaceId === 'string' && society.externalPlaceId.trim().length > 0;
  }

  private hasCoordinates(society: Society): boolean {
    return typeof society.latitude === 'number' && Number.isFinite(society.latitude)
      && typeof society.longitude === 'number' && Number.isFinite(society.longitude)
      && society.latitude >= -90 && society.latitude <= 90
      && society.longitude >= -180 && society.longitude <= 180;
  }

  private validCoordinates(latitude: number, longitude: number): boolean {
    return Number.isFinite(latitude) && Number.isFinite(longitude)
      && latitude >= -90 && latitude <= 90 && longitude >= -180 && longitude <= 180;
  }

  private escapeHtml(value: string): string {
    return value.replace(/[&<>"']/g, character => ({
      '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#039;',
    })[character]!);
  }
}
