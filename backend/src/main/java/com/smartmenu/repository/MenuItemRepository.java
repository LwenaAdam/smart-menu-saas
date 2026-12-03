package com.smartmenu.repository;

import com.smartmenu.model.MenuItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * MenuItem Repository
 */
@Repository
public interface MenuItemRepository extends JpaRepository<MenuItem, Long> {
    
    // Find all menu items for a specific restaurant/user
    List<MenuItem> findByUserId(String userId);
    
    // Find by category
    List<MenuItem> findByUserIdAndCategory(String userId, String category);
    
    // Find available items only
    List<MenuItem> findByUserIdAndAvailableTrue(String userId);
    
    // Find featured items
    List<MenuItem> findByUserIdAndFeaturedTrue(String userId);
    
    // Count methods for dashboard statistics
    long countByUserIdAndAvailableTrue(String userId);

    // Platform owner analytics queries
    long countByAvailableTrue();

    @Query("SELECT m.userId, COUNT(m) FROM MenuItem m GROUP BY m.userId")
    List<Object[]> countMenuItemsByUser();
}
