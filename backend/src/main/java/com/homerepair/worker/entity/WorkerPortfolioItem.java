package com.homerepair.worker.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "worker_portfolio_items")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorkerPortfolioItem {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "worker_profile_id", nullable = false, updatable = false)
  private WorkerProfile profile;

  @Column(name = "storage_key", nullable = false)
  private String storageKey;

  @Column(nullable = false, length = 100)
  private String title;

  @Column(nullable = false, length = 1000)
  private String description;

  public WorkerPortfolioItem(
      WorkerProfile profile, String storageKey, String title, String description) {
    this.profile = profile;
    this.storageKey = storageKey;
    update(title, description);
  }

  public void update(String title, String description) {
    this.title = title == null ? "" : title.strip();
    this.description = description == null ? "" : description.strip();
  }
}
