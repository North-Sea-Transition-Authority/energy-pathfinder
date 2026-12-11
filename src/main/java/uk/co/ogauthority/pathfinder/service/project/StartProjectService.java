package uk.co.ogauthority.pathfinder.service.project;

import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.co.ogauthority.pathfinder.auth.AuthenticatedUserAccount;
import uk.co.ogauthority.pathfinder.energyportal.model.entity.organisation.PortalOrganisationGroup;
import uk.co.ogauthority.pathfinder.model.entity.project.Project;
import uk.co.ogauthority.pathfinder.model.entity.project.ProjectDetail;
import uk.co.ogauthority.pathfinder.model.enums.project.ProjectStatus;
import uk.co.ogauthority.pathfinder.model.enums.project.ProjectType;
import uk.co.ogauthority.pathfinder.model.form.project.selectoperator.ProjectOperatorForm;
import uk.co.ogauthority.pathfinder.repository.project.ProjectDetailsRepository;
import uk.co.ogauthority.pathfinder.repository.project.ProjectRepository;

/**
 * Service to create the required entities for a functioning Project to exist.
 */
@Service
public class StartProjectService {

  public static final Integer FIRST_VERSION = 1;
  public static final boolean CURRENT_VERSION = true;

  private final ProjectRepository projectRepository;
  private final ProjectDetailsRepository projectDetailsRepository;
  private final ProjectOperatorService projectOperatorService;

  @Autowired
  public StartProjectService(ProjectRepository projectRepository,
                             ProjectDetailsRepository projectDetailsRepository,
                             ProjectOperatorService projectOperatorService) {
    this.projectRepository = projectRepository;
    this.projectDetailsRepository = projectDetailsRepository;
    this.projectOperatorService = projectOperatorService;
  }


  /**
   * Create a draft project and projectOperator for the provided user.
   */
  private ProjectDetail startProject(
      AuthenticatedUserAccount user,
      ProjectType projectType,
      Consumer<ProjectDetail> projectOperatorCreator
  ) {
    var project = new Project();
    var projectDetails = new ProjectDetail(
        project,
        ProjectStatus.DRAFT,
        user.getWuaId(),
        FIRST_VERSION,
        CURRENT_VERSION,
        projectType
    );
    projectRepository.save(project);
    projectDetailsRepository.save(projectDetails);
    projectOperatorCreator.accept(projectDetails);

    return projectDetails;
  }

  /**
   * Create an infrastructure project, erroring if the user is not in a team for the selected operator.
   */
  @Transactional
  public ProjectDetail createInfrastructureProject(
      AuthenticatedUserAccount user,
      ProjectOperatorForm projectOperatorForm
  ) {
    return startProject(
        user,
        ProjectType.INFRASTRUCTURE,
        projectDetail -> projectOperatorService.createOrUpdateProjectOperator(projectDetail, projectOperatorForm, user)
    );
  }

  /**
   * Create an infrastructure project for any operator, without checking the user is in a team for that operator.
   * Only for use by development tooling.
   */
  @Transactional
  public ProjectDetail createInfrastructureProjectWithoutOperatorAccessCheck(
      AuthenticatedUserAccount user,
      ProjectOperatorForm projectOperatorForm
  ) {
    return startProject(
        user,
        ProjectType.INFRASTRUCTURE,
        projectDetail -> projectOperatorService.createOrUpdateProjectOperator(projectDetail, projectOperatorForm)
    );
  }

  @Transactional
  public ProjectDetail createForwardWorkPlanProject(
      AuthenticatedUserAccount user,
      PortalOrganisationGroup portalOrganisationGroup
  ) {
    var projectOperatorForm = new ProjectOperatorForm();
    projectOperatorForm.setOperator(String.valueOf(portalOrganisationGroup.getOrgGrpId()));
    return startProject(
        user,
        ProjectType.FORWARD_WORK_PLAN,
        projectDetail -> projectOperatorService.createOrUpdateProjectOperator(projectDetail, projectOperatorForm)
    );
  }
}
